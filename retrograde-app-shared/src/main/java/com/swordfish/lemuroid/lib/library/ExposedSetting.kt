package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.lib.core.GpuLimits
import java.io.Serializable

data class ExposedSetting(
    val key: String,
    val titleId: Int,
    val values: ArrayList<Value> = arrayListOf(),
) : Serializable {
    /**
     * One choice. [neededTextureSize] is how wide a picture the graphics chip must hold for it (0 for none):
     * a choice the chip cannot hold is not offered, so a game cannot close on it.
     */
    data class Value(val key: String, val titleId: Int, val neededTextureSize: Int = 0) : Serializable {
        fun fitsThisPhone(): Boolean = neededTextureSize <= 0 || neededTextureSize <= GpuLimits.maxTextureSize()
    }

    /** The choices this phone can use. */
    fun valuesForThisPhone(): List<Value> = values.filter { it.fitsThisPhone() }
}
