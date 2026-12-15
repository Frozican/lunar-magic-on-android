package de.frozican.smweditor

/** Full vanilla sprite / object name tables (IDs 0x00-0xFF / 0x00-0x3F). */
object SpriteNames {
    val names = arrayOf(
        "Green Koopa, no shell","Red Koopa, no shell","Blue Koopa, no shell","Yellow Koopa, no shell",
        "Green Koopa","Red Koopa","Blue Koopa","Yellow Koopa","Green flying Koopa","Green bouncing Koopa",
        "Red vertical flying Koopa","Red horizontal flying Koopa","Yellow Koopa with wings","Bob-omb","Keyhole","Goomba",
        "Bouncing Goomba with wings","Buzzy Beetle","Unused","Spiny","Spiny falling","Fish, horizontal","Fish, vertical",
        "Fish, generator","Surface jumping fish","Display message","Classic Piranha Plant","Bouncing football","Bullet Bill",
        "Hopping flame","Lakitu","Magikoopa","Magikoopa magic","Moving coin","Green net Koopa, vertical","Red net Koopa, vertical",
        "Green net Koopa, horizontal","Red net Koopa, horizontal","Thwomp","Thwimp","Big Boo","Koopa Kid",
        "Upside-down Piranha Plant","Sumo Brother lightning","Yoshi egg","Baby Yoshi","Spike Top","Portable springboard",
        "Dry Bones, throws bones","Bony Beetle","Dry Bones, ledge","Fireball, vertical","Boss fireball","Yoshi",
        "Unused (crash)","Boo","Eerie","Eerie, wave","Urchin, fixed","Urchin, wall detect","Urchin, wall follow","Rip Van Fish",
        "P-Switch","Para-Goomba","Para-Bomb","Dolphin, horizontal","Dolphin 2, horizontal","Dolphin, vertical","Torpedo Ted",
        "Directional coins","Diggin' Chuck","Swimming/jumping fish","Diggin' Chuck rock","Growing/shrinking pipe","Goal sphere",
        "Pipe Lakitu","Exploding block","Monty Mole, ground","Monty Mole, ledge","Jumping Piranha Plant","Jumping Piranha, fire",
        "Ninji","Moving ledge hole","Throw block sprite","Climbing net door","Checkerboard platform H","Flying rock platform H",
        "Checkerboard platform V","Flying rock platform V","Turn block bridge H+V","Turn block bridge H","Brown platform, water",
        "Checkerboard platform, falls","Orange platform, water","Orange platform, forever","Brown platform on chain",
        "Flat switch palace switch","Floating skulls","Brown platform, line-guided","Checker/brown platform, line-guided",
        "Rope mechanism","Chainsaw, line-guided","Upside-down chainsaw","Grinder, line-guided","Fuzz Ball, line-guided",
        "Unused","Coin game cloud","Springboard, left wall","Springboard, right wall","Invisible solid block","Dino Rhino",
        "Dino Torch","Pokey","Super Koopa, red swoop","Super Koopa, yellow swoop","Super Koopa, feather","Mushroom","Flower",
        "Star","Feather","1-UP","Growing vine","Firework","Goal tape","Princess Peach","Balloon","Flying red coin","Flying 1-UP",
        "Key","Changing item","Bonus game sprite","Left flying ? block","Flying ? block","Unused","Wiggler","Lakitu cloud",
        "Unused (winged cage)","Layer 3 smash","Bird from Yoshi's house","Smoke from Yoshi's house","Fireplace smoke / side exit","Ghost house exit sign",
        "Warp hole blocks","Scale platforms","Large gas bubble","Chargin' Chuck","Splitin' Chuck","Bouncin' Chuck",
        "Whistlin' Chuck","Clapin' Chuck","Unused (Chuck clone)","Puntin' Chuck","Pitchin' Chuck","Volcano Lotus","Sumo Brother",
        "Hammer Brother","Hammer Brother platform","Bubble","Ball and Chain","Banzai Bill","Bowser scene activator",
        "Bowser bowling ball","MechaKoopa","Grey platform on chain","Floating spike ball","Fuzzball/Sparky","HotHead",
        "Iggy ball","Blargg","Reznor","Fishbone","Rex","Wooden spike, down/up","Wooden spike, up/down","Fishin' Boo",
        "Boo block","Boo Buddies stream","Creating/eating block","Falling spike","Bowser statue fireball","Grinder",
        "Sinking fireball","Reflecting fireball","Carrot lift, upper right","Carrot lift, upper left","Info box","Timed lift",
        "Grey castle block H","Sliding Koopa","Bowser statue","Swooper bat","Mega Mole","Grey platform on lava",
        "Flying grey turnblocks","Blurp fish","Porcu-Puffer","Grey platform, falls","Big Boo boss","Dark room spotlight",
        "Invisible mushroom","Light switch block","Bullet Bill shooter","Torpedo launcher","Eerie generator",
        "Para-Goomba generator","Para-Bomb generator","Para generator","Dolphin left generator","Dolphin right generator",
        "Jumping fish generator","Turn off generator 2","Super Koopa generator","Bubble generator","Bullet Bill generator",
        "Bullet surrounded generator","Bullet diagonal generator","Bowser statue breath generator","Turn off generators",
        "Green Koopa shell","Red Koopa shell","Blue Koopa shell","Yellow Koopa shell","Unused","Green shell (special)",
        "Ghost ceiling","3 platforms on chains","Boo Buddies counter-clockwise","Boo Buddies clockwise","Swooper ceiling",
        "Reappearing ghosts generator","Candle flames","Unused","Auto-scroll 1","Layer 2 smash 1","Layer 2 scroll 1",
        "Unused","Layer 2 falls","Unused","Layer 2 scroll S","Unused","Unused","Layer 2 on/off","Auto-scroll level",
        "Fast BG scroll","Layer 2 sink","Unused","Unused","Unused","Unused","Unused","Unused","Unused","Unused","Unused","Unused","Unused")
    fun name(id: Int) = if (id in names.indices) names[id] else "Sprite %02X".format(id)
    fun category(id: Int): String = when (id) {
        in 0xC9..0xD9, 0xCB, 0xE5 -> "Generators/Shooters"
        in 0xE8..0xF5, 0x89, 0xE1, 0xE4, 0xE6 -> "Level effects"
        in 0x74..0x81, 0x83, 0x84, 0x7B, 0x7E, 0x7F, 0x2D, 0x2C, 0x35 -> "Items"
        in 0x55..0x68, 0x8F, 0xA3, 0xB7, 0xB8, 0xBA, 0xBB, 0xC0, 0xC4, 0xE0 -> "Platforms"
        0x28, 0x29, 0xA0, 0xA9, 0xC5 -> "Bosses"
        else -> "Enemies"
    }
}

object ObjectNames {
    val standard = arrayOf(
        "Extended object","Water (blue)","Water, surface","Water, other","Water, other surface","Coin","Coin, surface",
        "Water (other color)","Note block","Turn block","Coin block","Throw block","Muncher","Cement block",
        "Used block","Pipe","Pipe, upside-down","Bullet shooter","Bullet shooter, upside-down","Ledge","Ground ledge",
        "Midway/goal bar","Ground (grass top)","Direct Map16 page 0 (LM)","Direct Map16 page 1 (LM)",
        "Old GFX bypass (LM)","Old GFX bypass 2 (LM)","Music bypass (LM)","Direct Map16 (LM)","Entrance directive (LM)",
        "Direct Map16 pages 40-7F (LM)","Tileset specific 1","Tileset specific 2","Tileset specific 3","Tileset specific 4",
        "Tileset specific 5","Tileset specific 6","Tileset specific 7","Tileset specific 8","Tileset specific 9",
        "Tileset specific 10","Tileset specific 11","Tileset specific 12","Tileset specific 13","Tileset specific 14",
        "Tileset specific 15","Tileset specific 16","Tileset specific 17","Tileset specific 18","Tileset specific 19",
        "Tileset specific 20","Tileset specific 21","Tileset specific 22","Tileset specific 23","Tileset specific 24",
        "Tileset specific 25","Tileset specific 26","Tileset specific 27","Tileset specific 28","Tileset specific 29",
        "Tileset specific 30","Tileset specific 31","Tileset specific 32","Slope/edge (tileset specific)")
    fun name(id: Int) = if (id in standard.indices) standard[id] else "Object %02X".format(id)
    fun category(id: Int): String = when (id) {
        in 1..7 -> "Water/Coins"; in 8..14 -> "Blocks"; in 15..18 -> "Pipes/Shooters"
        in 19..21 -> "Ground/Goal"; in 22..29 -> "LM special"; else -> "Tileset specific"
    }
    /** Extended objects (object 0, settings = extended id), common ones named. */
    fun extendedName(id: Int): String = when (id) {
        0x00 -> "Screen exit (old)"; 0x01 -> "Screen jump"; 0x02 -> "Secondary exit (LM)"
        0x03 -> "Screen jump (LM)"; in 0x10..0x1F -> "Single tile %02X".format(id)
        in 0x51..0x54 -> "Line guide"; 0x68 -> "Midway bar"; in 0x75..0x7B -> "Decoration"
        else -> "Extended %02X".format(id)
    }
}
