package fr.fugue.wear.data

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Optional file-based configuration, for local testing without typing
 * credentials on the watch. When present, it takes priority over the
 * on-screen login and the stored credentials.
 *
 * The file is looked up in two places (first match wins):
 *   1. internal storage: files/fugue.properties
 *      push with: adb shell run-as fr.fugue.wear sh -c 'cat > files/fugue.properties' < fugue.properties
 *      (or simply: ./scripts/push-config.sh)
 *   2. app-specific external storage: Android/data/fr.fugue.wear/files/fugue.properties
 *      push with: adb push fugue.properties /sdcard/Android/data/fr.fugue.wear/files/
 *      (blocked on some Android versions)
 *
 * Format: key=value lines, '#' comments, blank lines ignored.
 *   email=you@example.com
 *   password=secret
 *   tracker_id=abc123   # optional: skip pet selection
 *   pet_name=Rex        # optional: display name used with tracker_id
 *   pet_id=abc123       # optional
 */
data class FileConfig(
    val email: String,
    val password: String,
    val trackerId: String? = null,
    val petName: String? = null,
    val petId: String? = null,
    val sourcePath: String = ""
) {
    companion object {
        private const val TAG = "FugueFileConfig"
        const val FILE_NAME = "fugue.properties"

        fun load(context: Context): FileConfig? {
            val candidates = mutableListOf<File>()
            candidates.add(File(context.filesDir, FILE_NAME))
            context.getExternalFilesDir(null)?.let { candidates.add(File(it, FILE_NAME)) }

            for (file in candidates) {
                Log.d(TAG, "Looking for config at ${file.absolutePath} (exists=${file.exists()})")
                if (!file.exists()) continue
                try {
                    val props = parse(file)
                    val email = props["email"] ?: props["username"]
                    val password = props["password"] ?: props["token"]
                    if (email.isNullOrBlank() || password.isNullOrBlank()) {
                        Log.w(TAG, "Config file ${file.absolutePath} has no email/password, ignoring")
                        continue
                    }
                    Log.i(TAG, "Using config file ${file.absolutePath}")
                    return FileConfig(
                        email = email.trim(),
                        password = password.trim(),
                        trackerId = props["tracker_id"]?.trim()?.ifBlank { null },
                        petName = props["pet_name"]?.trim()?.ifBlank { null },
                        petId = props["pet_id"]?.trim()?.ifBlank { null },
                        sourcePath = file.absolutePath
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to read config file ${file.absolutePath}", e)
                }
            }
            return null
        }

        private fun parse(file: File): Map<String, String> {
            val result = mutableMapOf<String, String>()
            file.readLines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                    return@forEach
                }
                val idx = trimmed.indexOf('=')
                if (idx > 0) {
                    result[trimmed.substring(0, idx).trim()] = trimmed.substring(idx + 1).trim()
                }
            }
            return result
        }
    }
}
