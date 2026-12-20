package fr.fugue.wear.data

import android.content.Context
import android.util.Log
import fr.fugue.wear.BuildConfig
import java.io.File

/**
 * Optional local configuration, for testing without typing credentials
 * on the watch. Two sources, in priority order:
 *
 *   1. Build-time: a fugue.properties file at the repo root is read by
 *      Gradle and embedded into BuildConfig when the APK is built.
 *      Rebuild and reinstall the app after editing it.
 *   2. Runtime: a fugue.properties file pushed on the watch itself
 *      (see scripts/push-config.sh), read at startup.
 *
 * When present, either source takes priority over the stored credentials
 * and the on-screen login.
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
    val sourceLabel: String = FILE_NAME
) {
    companion object {
        private const val TAG = "FugueFileConfig"
        const val FILE_NAME = "fugue.properties"
        const val BUILD_CONFIG_LABEL = "build config"

        /**
         * Config embedded at build time from the repo-root fugue.properties.
         * Returns null when the APK was built without that file.
         */
        fun fromBuildConfig(): FileConfig? {
            val email = BuildConfig.TRACTIVE_EMAIL
            val password = BuildConfig.TRACTIVE_PASSWORD
            if (email.isBlank() || password.isBlank()) return null
            Log.i(TAG, "Using credentials embedded at build time")
            return FileConfig(
                email = email,
                password = password,
                trackerId = BuildConfig.TRACTIVE_TRACKER_ID.ifBlank { null },
                petName = BuildConfig.TRACTIVE_PET_NAME.ifBlank { null },
                petId = BuildConfig.TRACTIVE_PET_ID.ifBlank { null },
                sourceLabel = BUILD_CONFIG_LABEL
            )
        }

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
                        sourceLabel = FILE_NAME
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
