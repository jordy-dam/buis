"""Every case is a real pair from the provider: a wrong merge hides a channel, a missed one shows it twice."""
import json, unittest
from voeg_samen import RULES as RULES_FILE, merge

RULES = json.loads(RULES_FILE.read_text())


def together(a, b, ga="", gb="", rules=RULES):
    return len(merge([(1, a, ga), (2, b, gb)], rules)[0]) == 1


class Samenvoegen(unittest.TestCase):
    def test_same_channel(self):
        for a, b in [("RTL 4", "VIDEOLAND┃ RTL 4"), ("TV538", "TV 538"), ("SLAM!", "SLAM!TV"), ("RTV OOST", "TV OOST"),
                     ("HORSE AND COUNTRY", "HORSE & COUNTRY TV"), ("NGC WILD", "NATIONAL GEOGRAPHIC WILD")]:
            self.assertTrue(together(a, b), (a, b))

    def test_guide_id_helps_when_names_fit(self):
        self.assertTrue(together("VERONICA / DISNEYXD", "VERONICA / DINSEYXD", "v.nl", "v.nl"))
        self.assertTrue(together("ESPN", "ESPN 1", "espn.nl", "espn.nl"))
        self.assertFalse(together("ESPN", "ESPN 1"))  # without it, no proof

    def test_wrong_guide_id_does_not_merge(self):
        for a, b in [("NPO 2", "NPO 2 EXTRA"), ("NATIONAL GEOGRAPHIC", "NATIONAL GEOGRAPHIC WILD"),
                     ("STINGRAY DJAZZ", "STINGRAY I-CONCERTS"), ("TV NOORD", "NOORD HOLLAND (NH)")]:
            self.assertFalse(together(a, b, "x.nl", "x.nl"), (a, b))

    def test_other_channels_stay_apart(self):
        for a, b in [("ESPN 1", "ESPN 2"), ("VIAPLAY TV", "VIAPLAY TV+"), ("VIAPLAY FORMULE 1", "VIAPLAY FORMULE 2 HD"),
                     ("F1 TV┃ LEC LECLERC ┃ FERRARI", "F1 TV┃ HAM HAMILTON ┃ FERRARI"), ("HISTORY", "HISTORY HIT")]:
            self.assertFalse(together(a, b), (a, b))

    def test_apart_beats_a_detour(self):
        rules = {"samen": [["A1", "B1"], ["B1", "C1"]], "apart": [["A1", "C1"]]}
        groups, _ = merge([(1, "A1", ""), (2, "B1", ""), (3, "C1", "")], rules)
        self.assertEqual(2, len(groups))

    def test_unsettled_pair_is_reported(self):
        self.assertEqual(1, len(merge([(1, "ORTS", "x.nl"), (2, "KETNET", "x.nl")], RULES)[1]))


if __name__ == "__main__":
    unittest.main()
