package com.astrix.gallerix.data

/**
 * Android's shared storage does not care about capital letters in folder names: "Pictures" and "pictures" are
 * the same folder. The photo database, however, keeps whichever spelling each file was saved with, so one folder
 * can end up listed twice. This picks one spelling for every folder.
 *
 * Plain Kotlin, no Android, so it is easy to test.
 */
object FolderCase {

    /**
     * [counts]: every folder path that occurs ("Pictures/Screenshots/", with the slash at the end) and how many
     * files it holds. Returns, for each of those paths, the path written with one agreed spelling.
     *
     * The spelling is chosen folder by folder (so "Pictures/a/" and "pictures/b/" end up under the same
     * "Pictures/"): a spelling that starts with a capital letter wins, then the one used by more files, then the
     * one that sorts first. This does not depend on counts alone, so a folder keeps its spelling (and its id)
     * when you add a few files.
     */
    fun canonicalize(counts: Map<String, Int>): Map<String, String> {
        // For each folder (compared without capitals) how often each spelling of its own name is used
        val votes = HashMap<String, HashMap<String, Int>>()
        for ((path, n) in counts) {
            var key = ""
            for (part in parts(path)) {
                key += part.lowercase() + "/"
                val spellings = votes.getOrPut(key) { HashMap() }
                spellings[part] = (spellings[part] ?: 0) + n
            }
        }
        val winner = HashMap<String, String>()
        for ((key, spellings) in votes) {
            winner[key] = spellings.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.key.first().isUpperCase() }
                        .thenByDescending { it.value }
                        .thenBy { it.key }
                )
                .first().key
        }
        val result = HashMap<String, String>()
        for (path in counts.keys) {
            var key = ""
            val sb = StringBuilder()
            for (part in parts(path)) {
                key += part.lowercase() + "/"
                sb.append(winner[key] ?: part).append('/')
            }
            result[path] = sb.toString()
        }
        return result
    }

    private fun parts(path: String): List<String> = path.split('/').filter { it.isNotEmpty() }
}