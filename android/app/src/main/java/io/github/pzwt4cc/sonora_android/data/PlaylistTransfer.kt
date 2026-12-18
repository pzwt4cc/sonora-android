package io.github.pzwt4cc.sonora_android.data

internal data class PlaylistImportEntry(
    val pathOrUri: String,
    val displayTitle: String? = null,
)

internal object PlaylistTransfer {
    fun parsePlaylistText(rawText: String): List<PlaylistImportEntry> {
        val text = rawText.removePrefix("\uFEFF")
        val lines = text.lines()
        val isPls = lines.any { it.trim().equals("[playlist]", ignoreCase = true) }
        return if (isPls) parsePls(lines) else parseM3u(lines)
    }

    private fun parseM3u(lines: List<String>): List<PlaylistImportEntry> {
        val out = ArrayList<PlaylistImportEntry>()
        var pendingTitle: String? = null
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingTitle = line.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }
                continue
            }
            if (line.startsWith("#")) continue
            out.add(PlaylistImportEntry(pathOrUri = line, displayTitle = pendingTitle))
            pendingTitle = null
        }
        return out
    }

    private fun parsePls(lines: List<String>): List<PlaylistImportEntry> {
        val files = LinkedHashMap<Int, String>()
        val titles = HashMap<Int, String>()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("[")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()
            if (value.isEmpty()) continue
            if (key.startsWith("File", ignoreCase = true)) {
                val idx = key.substring(4).toIntOrNull() ?: continue
                files[idx] = value
            } else if (key.startsWith("Title", ignoreCase = true)) {
                val idx = key.substring(5).toIntOrNull() ?: continue
                titles[idx] = value
            }
        }
        return files.entries
            .sortedBy { it.key }
            .map { (idx, path) ->
                PlaylistImportEntry(pathOrUri = path, displayTitle = titles[idx])
            }
    }

    fun matchLocalTracks(
        entries: List<PlaylistImportEntry>,
        localTracks: List<LocalTrack>,
    ): List<LocalTrack> {
        if (entries.isEmpty() || localTracks.isEmpty()) return emptyList()
        val byUri = HashMap<String, LocalTrack>(localTracks.size)
        val byPath = HashMap<String, LocalTrack>(localTracks.size)
        val byFileName = HashMap<String, LocalTrack>(localTracks.size)
        val byArtistTitle = HashMap<String, LocalTrack>(localTracks.size)
        val byTitle = HashMap<String, LocalTrack>(localTracks.size)
        for (track in localTracks) {
            byUri[track.contentUri.toString()] = track
            if (track.filePath.isNotBlank()) {
                val normPath = normalizePath(track.filePath)
                byPath[normPath] = track
                byFileName.putIfAbsent(fileNameOf(normPath), track)
            }
            val normTitle = normalizeText(track.title)
            if (normTitle.isNotEmpty()) {
                byTitle.putIfAbsent(normTitle, track)
                val normArtist = normalizeText(track.artist)
                if (normArtist.isNotEmpty()) {
                    byArtistTitle.putIfAbsent("$normArtist|$normTitle", track)
                }
            }
        }

        val matched = ArrayList<LocalTrack>(entries.size)
        val seenIds = HashSet<Long>()
        for (entry in entries) {
            val raw = entry.pathOrUri.trim()
            val normPath = normalizePath(raw)
            val fileName = fileNameOf(normPath)
            var found = byUri[raw]
                ?: byPath[normPath]
                ?: byFileName[fileName]
            if (found == null && !entry.displayTitle.isNullOrBlank()) {
                val disp = entry.displayTitle.trim()
                val splitIdx = disp.indexOf(" - ")
                if (splitIdx > 0) {
                    val artistPart = normalizeText(disp.substring(0, splitIdx))
                    val titlePart = normalizeText(disp.substring(splitIdx + 3))
                    found = byArtistTitle["$artistPart|$titlePart"] ?: byTitle[titlePart]
                } else {
                    found = byTitle[normalizeText(disp)]
                }
            }
            if (found == null) {
                val stem = fileName.substringBeforeLast('.')
                if (stem.isNotEmpty()) {
                    found = byTitle[normalizeText(stem)]
                }
            }
            if (found != null && seenIds.add(found.id)) {
                matched.add(found)
            }
        }
        return matched
    }

    fun exportToM3u8(playlistName: String, tracks: List<LocalTrack>): String = buildString {
        appendLine("#EXTM3U")
        if (playlistName.isNotBlank()) {
            appendLine("#PLAYLIST:${playlistName.replace('\n', ' ').trim()}")
        }
        for (track in tracks) {
            val secs = (track.durationMs / 1_000L).coerceAtLeast(0L)
            val artist = track.artist.replace('\n', ' ').trim()
            val title = track.title.replace('\n', ' ').trim()
            val label = if (artist.isNotEmpty()) "$artist - $title" else title
            appendLine("#EXTINF:$secs,$label")
            appendLine(track.filePath.ifBlank { track.contentUri.toString() })
        }
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trim().lowercase()

    private fun fileNameOf(normPath: String): String =
        normPath.substringAfterLast('/').substringBefore('?').trim()

    private val normalizeRegex = Regex("[^\\p{L}\\p{N}]+")

    private fun normalizeText(value: String): String =
        value.lowercase()
            .replace(normalizeRegex, " ")
            .trim()
}
