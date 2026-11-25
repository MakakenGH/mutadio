package app.mutadio.core.data

/** A directory response and whether it came from the on-disk fallback cache. */
data class DirectoryResult<T>(val data: T, val fromCache: Boolean)
