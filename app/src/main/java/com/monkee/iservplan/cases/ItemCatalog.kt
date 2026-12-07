package com.monkee.iservplan.cases

/**
 * Central catalog of original SurfSkin collectibles and collections.
 * All names, themes, and artKeys are original to SurfSkin.
 */
object ItemCatalog {

    val COLLECTIONS: List<CollectionDef> = listOf(
        CollectionDef(
            id = "surf_core",
            displayName = "Core-Linie",
            description = "Klare, technische Alltagslackierungen der ersten SurfSkin-Serie."
        ),
        CollectionDef(
            id = "surf_tide",
            displayName = "Gezeiten-Serie",
            description = "Maritime Farbverläufe zwischen Tiefsee, Gischt und Polarlicht."
        ),
        CollectionDef(
            id = "surf_apex",
            displayName = "Apex-Kollektion",
            description = "Seltene Sondermodelle mit markanten Kontrasten und Metallfinishes."
        )
    )

    val VALID_COLLECTION_IDS: Set<String> = COLLECTIONS.map { it.id }.toSet()

    val ITEMS: List<ItemDef> = listOf(
        // CONSUMER (4)
        ItemDef(
            id = "wk_slate_01",
            weaponName = "Vektor-9",
            skinName = "Schiefergrau",
            rarity = Rarity.CONSUMER,
            type = ItemType.WEAPON,
            description = "Matte Schieferbeschichtung für zuverlässige Standardeinsätze.",
            collectionId = "surf_core",
            artKey = "art_vektor9_slate"
        ),
        ItemDef(
            id = "wk_drift_02",
            weaponName = "Kestrel-12",
            skinName = "Treibsand",
            rarity = Rarity.CONSUMER,
            type = ItemType.WEAPON,
            description = "Schlichte Sandtönung mit feiner Körnung am Griff.",
            collectionId = "surf_core",
            artKey = "art_kestrel12_drift"
        ),
        ItemDef(
            id = "st_buoy_03",
            weaponName = "Bojen-Emblem",
            skinName = "Signalweiß",
            rarity = Rarity.CONSUMER,
            type = ItemType.STICKER,
            description = "Minimalistisches Hafen-Abzeichen für jedes Gehäuse.",
            collectionId = "surf_tide",
            artKey = "art_sticker_buoy"
        ),
        ItemDef(
            id = "wk_hull_04",
            weaponName = "Boreas-4",
            skinName = "Grafit",
            rarity = Rarity.CONSUMER,
            type = ItemType.WEAPON,
            description = "Unauffällige Grafitoberfläche ohne Glanzreflexe.",
            collectionId = "surf_core",
            artKey = "art_boreas4_hull"
        ),

        // INDUSTRIAL (4)
        ItemDef(
            id = "wk_harbor_05",
            weaponName = "Vektor-9",
            skinName = "Hafenblau",
            rarity = Rarity.INDUSTRIAL,
            type = ItemType.WEAPON,
            description = "Kühles Stahlblau mit hellen Markierungslinien.",
            collectionId = "surf_tide",
            artKey = "art_vektor9_harbor"
        ),
        ItemDef(
            id = "wk_oxide_06",
            weaponName = "Tidebreak-7",
            skinName = "Kupferoxid",
            rarity = Rarity.INDUSTRIAL,
            type = ItemType.WEAPON,
            description = "Verwitterter Türkis-Ton inspiriert von Küstenmetall.",
            collectionId = "surf_tide",
            artKey = "art_tidebreak7_oxide"
        ),
        ItemDef(
            id = "st_compass_07",
            weaponName = "Kompassrose",
            skinName = "Stahlstich",
            rarity = Rarity.INDUSTRIAL,
            type = ItemType.STICKER,
            description = "Geometrische Windrose in gedruckter Gravur-Optik.",
            collectionId = "surf_core",
            artKey = "art_sticker_compass"
        ),
        ItemDef(
            id = "wk_grid_08",
            weaponName = "Raptor-S",
            skinName = "Rasterlinie",
            rarity = Rarity.INDUSTRIAL,
            type = ItemType.WEAPON,
            description = "Technisches Koordinatenmuster auf hellem Aluminium.",
            collectionId = "surf_core",
            artKey = "art_raptors_grid"
        ),

        // MIL_SPEC (4)
        ItemDef(
            id = "wk_cobalt_09",
            weaponName = "Kestrel-12",
            skinName = "Kobaltkern",
            rarity = Rarity.MIL_SPEC,
            type = ItemType.WEAPON,
            description = "Kräftiges Kobaltblau mit abgesetzten Polymerkanten.",
            collectionId = "surf_core",
            artKey = "art_kestrel12_cobalt"
        ),
        ItemDef(
            id = "wk_riptide_10",
            weaponName = "Tidebreak-7",
            skinName = "Brandung",
            rarity = Rarity.MIL_SPEC,
            type = ItemType.WEAPON,
            description = "Dynamische Wellenlinien in Tiefblau und Eisweiß.",
            collectionId = "surf_tide",
            artKey = "art_tidebreak7_riptide"
        ),
        ItemDef(
            id = "st_crest_11",
            weaponName = "Wellenkamm",
            skinName = "Kobaltfolie",
            rarity = Rarity.MIL_SPEC,
            type = ItemType.STICKER,
            description = "Leicht schimmernder Sticker mit stilisierter Brandung.",
            collectionId = "surf_tide",
            artKey = "art_sticker_crest"
        ),
        ItemDef(
            id = "wk_arctic_12",
            weaponName = "Nordwind-20",
            skinName = "Polareis",
            rarity = Rarity.MIL_SPEC,
            type = ItemType.WEAPON,
            description = "Kältebeständige Beschichtung in klarem Eisblau.",
            collectionId = "surf_tide",
            artKey = "art_nordwind20_arctic"
        ),

        // RESTRICTED (4)
        ItemDef(
            id = "wk_amethyst_13",
            weaponName = "Boreas-4",
            skinName = "Nachtviolett",
            rarity = Rarity.RESTRICTED,
            type = ItemType.WEAPON,
            description = "Sattes Violett mit metallischen Akzenten am Lauf.",
            collectionId = "surf_apex",
            artKey = "art_boreas4_amethyst"
        ),
        ItemDef(
            id = "wk_prism_14",
            weaponName = "Raptor-S",
            skinName = "Brechung",
            rarity = Rarity.RESTRICTED,
            type = ItemType.WEAPON,
            description = "Kantige Farbflächen, die im Licht leicht changieren.",
            collectionId = "surf_apex",
            artKey = "art_raptors_prism"
        ),
        ItemDef(
            id = "st_aurora_15",
            weaponName = "Polarlicht-Siegel",
            skinName = "Violettglanz",
            rarity = Rarity.RESTRICTED,
            type = ItemType.STICKER,
            description = "Leuchtendes Bandmotiv aus der nördlichen Apex-Serie.",
            collectionId = "surf_apex",
            artKey = "art_sticker_aurora"
        ),
        ItemDef(
            id = "wk_abyss_16",
            weaponName = "Nordwind-20",
            skinName = "Tiefseegraben",
            rarity = Rarity.RESTRICTED,
            type = ItemType.WEAPON,
            description = "Dunkler Violett-Indigo-Verlauf für präzise Distanzmodelle.",
            collectionId = "surf_tide",
            artKey = "art_nordwind20_abyss"
        ),

        // CLASSIFIED (3)
        ItemDef(
            id = "wk_coral_17",
            weaponName = "Kestrel-12",
            skinName = "Korallenpuls",
            rarity = Rarity.CLASSIFIED,
            type = ItemType.WEAPON,
            description = "Intensives Pink-Koralle mit feinen Leuchtlinien.",
            collectionId = "surf_tide",
            artKey = "art_kestrel12_coral"
        ),
        ItemDef(
            id = "wk_neon_18",
            weaponName = "Vektor-9",
            skinName = "Magenta-Impuls",
            rarity = Rarity.CLASSIFIED,
            type = ItemType.WEAPON,
            description = "Kontraststarke Neon-Magenta-Lackierung auf Anthrazit.",
            collectionId = "surf_apex",
            artKey = "art_vektor9_neon"
        ),
        ItemDef(
            id = "st_pulse_19",
            weaponName = "Herzschlag-Marke",
            skinName = "Neonpink",
            rarity = Rarity.CLASSIFIED,
            type = ItemType.STICKER,
            description = "Seltener Frequenz-Sticker mit kräftigem Pink-Kontrast.",
            collectionId = "surf_apex",
            artKey = "art_sticker_pulse"
        ),

        // COVERT (3)
        ItemDef(
            id = "wk_crimson_20",
            weaponName = "Nordwind-20",
            skinName = "Karmesin-Echo",
            rarity = Rarity.COVERT,
            type = ItemType.WEAPON,
            description = "Tiefrotes Eloxalfinish mit scharfen Karbon-Inlays.",
            collectionId = "surf_apex",
            artKey = "art_nordwind20_crimson"
        ),
        ItemDef(
            id = "wk_ember_21",
            weaponName = "Tidebreak-7",
            skinName = "Glutkamm",
            rarity = Rarity.COVERT,
            type = ItemType.WEAPON,
            description = "Glühendes Rot-Orange auf mattschwarzem Grundkörper.",
            collectionId = "surf_apex",
            artKey = "art_tidebreak7_ember"
        ),
        ItemDef(
            id = "gl_scarlet_22",
            weaponName = "Steuermann-Handschuhe",
            skinName = "Scharlach-Naht",
            rarity = Rarity.COVERT,
            type = ItemType.GLOVES,
            description = "Verstärkte Taktikhandschuhe mit karmesinroten Nähten.",
            collectionId = "surf_apex",
            artKey = "art_gloves_scarlet"
        ),

        // SPECIAL (2)
        ItemDef(
            id = "kn_glacier_23",
            weaponName = "Gletscherklinge",
            skinName = "Kristallschliff",
            rarity = Rarity.SPECIAL,
            type = ItemType.KNIFE,
            description = "Handgeschliffene Klinge mit eisblauem Metallschimmer.",
            collectionId = "surf_tide",
            artKey = "art_knife_glacier"
        ),
        ItemDef(
            id = "gl_sovereign_24",
            weaponName = "Kapitäns-Handschuhe",
            skinName = "Goldhorizon",
            rarity = Rarity.SPECIAL,
            type = ItemType.GLOVES,
            description = "Exklusive Leder-Karbon-Handschuhe mit feinem Goldakzent.",
            collectionId = "surf_apex",
            artKey = "art_gloves_sovereign"
        )
    )

    private val itemsById: Map<String, ItemDef> = ITEMS.associateBy { it.id }

    fun findById(id: String): ItemDef? = itemsById[id]

    fun isValidCollection(collectionId: String): Boolean = collectionId in VALID_COLLECTION_IDS
}
