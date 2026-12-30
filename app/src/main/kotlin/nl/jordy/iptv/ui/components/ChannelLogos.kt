package nl.jordy.iptv.ui.components

import nl.jordy.iptv.data.epg.GuideSources

/**
 * Logos of Dutch channels without a background, drawn for a dark screen: the provider puts them all on a
 * beige plate. In the app itself (assets/logos), from github.com/tv-logo/tv-logos. That collection names no
 * licence and these are trademarks: fine on your own tv, not for spreading the app.
 */
object ChannelLogos {
    /** The clean logo of the channel called [name], else [provider]'s. */
    fun of(name: String, provider: String?): String? {
        val key = GuideSources.nameKey(name).let { ALIASES[it] ?: it }
        return if (key in KNOWN) "file:///android_asset/logos/$key.png" else provider
    }

    /** What providers call it, to the name of its file. */
    internal val ALIASES = mapOf(
        "100nl" to "100nltv", "history" to "historychannel", "crimeplusinvestigation" to "crimeandinvestigation", "discovery" to "discoverychannel",
        "investigationdiscovery" to "idinvestigationdiscovery", "id" to "idinvestigationdiscovery", "natgeo" to "nationalgeographic",
        "natgeowild" to "nationalgeographicwild", "disneyjunior" to "disneyjr", "viaplaytvplus" to "viaplaytv", "espn1" to "espn", "ziggosport1" to "ziggosport",
        "l1" to "l1tv", "tvnoord" to "rtvnoord", "tvoost" to "rtvoost", "tvdrenthe" to "rtvdrenthe", "tvutrecht" to "rtvutrecht", "tvrijnmond" to "rtvrijnmond",
        "tvgelderland" to "omroepgelderland", "tvwest" to "omroepwest", "rtvwest" to "omroepwest", "omroepfryslan" to "omropfryslan",
    )

    /** The files in assets/logos; ChannelLogosTest keeps the two the same. */
    internal val KNOWN: Set<String> = """
        100nltv 192tv 24kitchen 3voor12 animalplanet at5 babytv bbcentertainment bbcnl boomerang bvn cartoonnetwork cbsreality comedycentral
        comedycentralextra crimeandinvestigation curiositychannel dancetelevision discoverychannel discoveryscience disneychannel disneyjr dreamworkschannel
        eentertainment espn espn2 espn3 espn4 espn5 espn6 espnultra eurosport1 eurosport2 evangelischeomroep extremesportschannel family7 fashiontv
        film1action film1drama film1family film1premiere fox historychannel horseandcountry idinvestigationdiscovery l1tv lovenature mezzo mezzolive mtv
        mtv90s mtvhits mtvlive mtvmusic24 myzentv nationalgeographic nationalgeographicwild net5 nh nhnieuws nickelodeon nickjr nickmusic nicktoons njam npo1
        npo1extra npo2 npo2extra npo3 nponieuws npopolitiek npopolitiekennieuws nposport npothemakanalen npozapp npozappelin npozappelinextra omroepbrabant
        omroepflevoland omroepgelderland omroepwest omroepzeeland omropfryslan ons outtv paramountnetwork pebbletv rtl4 rtl5 rtl7 rtl8 rtlcrime rtllounge
        rtltelekids rtlz rtv7 rtvdrenthe rtvnoord rtvoost rtvrijnmond rtvutrecht sbs6 sbs9 shortstv slamtv spike starchannel stingrayclassica stingraydjazz
        stingraylitetv tlc tommytv tv538 tvoranje tvrain utsavgold utsavplus veronica veronicadisneyxd viaplay viaplaytv viaplayxtra videoland xite xmo
        ziggosport ziggosport2 ziggosport3 ziggosport4 ziggosport5 ziggosport6 ziggosportextra ziggosportextra1 ziggosportextra2 ziggotv
    """.trim().split(Regex("\\s+")).toSet()
}
