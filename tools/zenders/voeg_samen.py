#!/usr/bin/env python3
"""Merges the versions of each live channel in a BUIS database (read-only) and reports the doubts.

    python3 voeg_samen.py iptv.db [--land NL] [--lijst]

Three steps, from certain to less certain:
1. same name after tidying (spaces, punctuation, "TV"/"CHANNEL"/"HD" at the end, "VIDEOLAND┃");
2. same guide id AND names that don't contradict each other. The provider reuses guide ids
   (npo2.nl is on NPO 2 EXTRA too), so the id alone never merges;
3. zender-regels.json, the same file the app uses: "samen" merges, "apart" always wins. Settle a printed doubt by adding it there.
"""
import argparse, json, re, sqlite3
from collections import defaultdict
from itertools import combinations
from pathlib import Path

# The app's own file, so a pair settled here is settled on the tv too (ChannelMerge.kt has the same steps).
RULES = Path(__file__).parents[2] / "app/src/main/resources/zender-regels.json"

# A word only one of two names has, that makes it another channel.
OTHER = {"EXTRA", "WILD", "KIDS", "SPORT", "NEWS", "PLUS", "FAMILY", "ACTION", "DRAMA", "EVENT", "PPV"}


def words(name):
    n = name.upper()
    # "VIDEOLAND┃ RTL 4" is RTL 4; with more bars ("F1 TV┃ HAM HAMILTON ┃ FERRARI") every part counts.
    if n.count("┃") == 1:
        n = n.split("┃")[1]
    n = n.replace("&", " AND ").replace("+", " PLUS ")
    n = [w for w in re.findall(r"[^\W_]+", n) if w not in ("HD", "FHD", "UHD", "SD")]
    while len(n) > 1 and n[-1] in ("TV", "CHANNEL"):
        n.pop()
    # Regional broadcasters go by all of these: "RTV OOST", "TV OOST", "OMROEP GELDERLAND".
    if len(n) > 1 and not n[1].isdigit() and n[0] in ("RTV", "TV", "OMROEP", "OMROP"):
        n[0] = "OMROEP"
    return n


def key(name):
    # "SLAM!TV": the TV is stuck to the punctuation, which words() already split off.
    return "".join(words(name)) or name.upper()


def distance(a, b):
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        prev, row = row, [i]
        for j, y in enumerate(b, 1):
            row.append(min(prev[j] + 1, row[-1] + 1, prev[j - 1] + (x != y)))
    return row[-1]


def contradict(a, b):
    """Another number or a telling word: certainly two channels. "ESPN" is "ESPN 1"."""
    na, nb = (re.findall(r"\d+", key(x)) or ["1"] for x in (a, b))
    return na != nb or bool((set(words(a)) ^ set(words(b))) & OTHER)


def compatible(a, b):
    """Can two names with the same guide id be one channel?"""
    if contradict(a, b):
        return False
    ka, kb = sorted((key(a), key(b)), key=len)
    return kb.startswith(ka) and len(ka) >= 4 or len(ka) >= 7 and distance(ka, kb) <= 2


def merge(channels, rules):
    """channels: [(id, name, guide id)] -> (groups of ids, doubts as (name, name, why))."""
    parent = {}
    names = defaultdict(set)
    def find(k):
        parent.setdefault(k, k)
        while parent[k] != k:
            k = parent[k]
        return k
    apart = {frozenset(map(key, p)) for g in rules["apart"] for p in combinations(g, 2)}
    members = lambda r: [k for k in list(parent) if find(k) == r]
    def union(a, b):
        ra, rb = find(a), find(b)
        if ra != rb and not any(frozenset((x, y)) in apart for x in members(ra) for y in members(rb)):
            parent[rb] = ra

    by_guide, guides = defaultdict(set), defaultdict(set)
    for _, name, guide in channels:
        k = key(name)
        find(k); names[k].add(name.upper())
        if guide:
            by_guide[guide.lower()].add(k); guides[k].add(guide.lower())
    for g in rules["samen"]:
        for other in g[1:]:
            union(key(g[0]), key(other))
    pairs = {p for ks in by_guide.values() for p in combinations(sorted(ks), 2)}
    show = lambda k: min(names[k])
    for a, b in sorted(pairs):
        if compatible(show(a), show(b)):
            union(a, b)
    doubts = [(show(a), show(b), "zelfde gids-id, andere naam") for a, b in sorted(pairs)
              if find(a) != find(b) and not contradict(show(a), show(b))
              and not any(frozenset((x, y)) in apart for x in members(find(a)) for y in members(find(b)))]
    groups = defaultdict(list)
    for cid, name, _ in channels:
        groups[find(key(name))].append((cid, name))
    return list(groups.values()), doubts


def main():
    p = argparse.ArgumentParser()
    p.add_argument("db"); p.add_argument("--land", default="NL"); p.add_argument("--lijst", action="store_true")
    o = p.parse_args()
    rows = sqlite3.connect(f"file:{o.db}?mode=ro", uri=True).execute(
        "SELECT l.streamId, l.name, coalesce(l.epgChannelId, '') FROM live_channel l "
        "JOIN category c ON c.type = 'LIVE' AND c.id = l.categoryId "
        "WHERE c.country = ? AND l.name NOT LIKE '☰%' ORDER BY c.sortIndex, l.sortIndex", (o.land,)).fetchall()
    rules = json.loads(RULES.read_text())
    groups, doubts = merge(rows, rules)
    exact = len({r[1].upper() for r in rows})
    guided = {r[0] for r in rows if r[2]}
    # A channel has a guide or comes in versions; the rest are event slots and on-demand loops.
    real = [g for g in groups if len(g) > 1 or g[0][0] in guided]
    names = {n.upper() for g in real for _, n in g}
    print(f"{len(rows)} regels -> {exact} op exacte naam -> {len(groups)} met dit script")
    print(f"waarvan {len(real)} zenders ({sum(map(len, real))} regels) en {len(groups) - len(real)} losse event-/on-demandkanalen")
    print(f"die zenders hebben samen {len(names)} verschillende namen: {len(names) - len(real)} dubbel bij exacte naam")
    print("\nSamengevoegd ondanks andere naam:")
    for g in groups:
        n = list(dict.fromkeys(x.upper() for _, x in g))
        if len(n) > 1: print("  " + " = ".join(n))
    print("\nTwijfel (niet samengevoegd; zet in zender-regels.json):")
    for a, b, why in doubts: print(f"  {a} | {b}  ({why})")
    if o.lijst:
        print("\nZenders:\n  " + " ; ".join(f"{g[0][1]} ({len(g)})" for g in real))


if __name__ == "__main__":
    main()
