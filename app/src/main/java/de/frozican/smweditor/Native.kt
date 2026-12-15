package de.frozican.smweditor

object Native {
    init { System.loadLibrary("tas") }
    external fun init(corePath: String, romPath: String, dir: String): Boolean
    external fun runFrame(buttons: Int)
    external fun reset()
    external fun frameInfo(): IntArray
    external fun getFrame(): IntArray
    external fun serialize(): ByteArray?
    external fun unserialize(data: ByteArray): Boolean
    external fun readRam(addr: Int, len: Int): ByteArray?
    external fun audioRate(): Int
    external fun getAudio(): ShortArray
    external fun lastError(): String
}

/** libretro joypad ids: B Y Select Start Up Down Left Right A X L R */
fun btnBit(id: Int) = 1 shl id
