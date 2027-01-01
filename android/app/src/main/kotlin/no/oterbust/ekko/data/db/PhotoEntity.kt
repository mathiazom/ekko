package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** [path] is relative to the server address, which may change. */
@Entity
data class PhotoEntity(@PrimaryKey val id: String, val path: String)
