package io.github.realeo1704.volumemixershizuku.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class AudioOutputInfo(
    val id: Int,
    val type: Int,
    val name: String,
) : Parcelable
