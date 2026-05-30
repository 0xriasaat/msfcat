package com.example.data

import android.content.Context
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * A selectable on-device model variant. The AICore-backed Prompt API selects models by
 * [releaseStage] (STABLE = Gemini Nano, PREVIEW = newest Gemma 4 build) and [preference]
 * (FULL quality vs FAST latency). [status] is the live AICore [FeatureStatus] for this combo;
 * [isDownloaded] is true only when the model is present on-device and ready (AVAILABLE).
 */
data class OnDeviceModel(
    val id: String,
    val label: String,
    val releaseStage: Int,
    val preference: Int,
    val status: Int = FeatureStatus.UNAVAILABLE
) {
    val isDownloaded: Boolean get() = status == FeatureStatus.AVAILABLE
    val isDownloadable: Boolean get() = status == FeatureStatus.DOWNLOADABLE
    val isUnavailable: Boolean get() = status == FeatureStatus.UNAVAILABLE
    val statusLabel: String
        get() = when (status) {
            FeatureStatus.AVAILABLE -> "Downloaded"
            FeatureStatus.DOWNLOADABLE -> "Not downloaded"
            FeatureStatus.DOWNLOADING -> "Downloading…"
            else -> "Unavailable"
        }
}

/** Live state of an AICore model download, surfaced to the UI. */
sealed interface ModelDownloadState {
    object Idle : ModelDownloadState
    data class Downloading(val modelId: String, val downloadedBytes: Long) : ModelDownloadState
    data class Completed(val modelId: String) : ModelDownloadState
    data class Failed(val modelId: String, val message: String) : ModelDownloadState
}

/**
 * On-device GenAI for the lab console.
 *
 * Real inference runs through the ML Kit GenAI **Prompt API**, which is backed by
 * **Android AICore** and executes the system-managed model on the device NPU
 * (e.g. Snapdragon Hexagon on Galaxy S25/S26). On AICore Developer Preview devices the
 * latest `PREVIEW` model is the Gemma 4 (E2B) build, so we request the preview/full model.
 *
 * If AICore / the model is not available on the device (not enrolled in the preview,
 * unsupported hardware, or still downloading), we fall back to the bundled offline
 * educational templates so the UI always produces a useful response.
 *
 * Public surface is intentionally unchanged from the old mock repository:
 * `generateContent(prompt, useOnDeviceModel)` returns a `Flow<String>` that emits the
 * progressively-accumulated response text.
 */
object GemmaRepository {

    @Volatile
    private var appContext: Context? = null

    // Lazily created, reused across queries. Closed implicitly with the process.
    @Volatile
    private var model: GenerativeModel? = null

    // The model variants AICore can expose. We probe each for live availability.
    private val baseModels = listOf(
        OnDeviceModel("preview-full", "Gemma 4 · Preview · Full", ModelReleaseStage.PREVIEW, ModelPreference.FULL),
        OnDeviceModel("preview-fast", "Gemma 4 · Preview · Fast", ModelReleaseStage.PREVIEW, ModelPreference.FAST),
        OnDeviceModel("stable-full", "Gemini Nano · Stable · Full", ModelReleaseStage.STABLE, ModelPreference.FULL),
        OnDeviceModel("stable-fast", "Gemini Nano · Stable · Fast", ModelReleaseStage.STABLE, ModelPreference.FAST),
    )

    private val _modelOptions = MutableStateFlow(baseModels)
    /** All variants with their last-probed AICore status. Filter `isDownloaded` for the picker. */
    val modelOptions: StateFlow<List<OnDeviceModel>> = _modelOptions.asStateFlow()

    private val _selectedModelId = MutableStateFlow<String?>(null)
    val selectedModelId: StateFlow<String?> = _selectedModelId.asStateFlow()

    private val _downloadState = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    /** Live download progress for the variant currently being fetched via AICore. */
    val downloadState: StateFlow<ModelDownloadState> = _downloadState.asStateFlow()

    /** Call once (e.g. from MainActivity.onCreate) so AICore has an application context. */
    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Probe AICore for each model variant's [FeatureStatus] (which ones are downloaded).
     * Auto-selects the first downloaded variant if the current selection isn't downloaded.
     * Does not trigger any downloads.
     */
    suspend fun refreshAvailableModels() {
        val probed = baseModels.map { m ->
            val status = try {
                val cfg = generationConfig {
                    modelConfig = modelConfig {
                        releaseStage = m.releaseStage
                        preference = m.preference
                    }
                }
                Generation.getClient(cfg).checkStatus()
            } catch (t: Throwable) {
                FeatureStatus.UNAVAILABLE
            }
            m.copy(status = status)
        }
        _modelOptions.value = probed

        val downloaded = probed.filter { it.isDownloaded }
        val current = _selectedModelId.value
        if (current == null || downloaded.none { it.id == current }) {
            _selectedModelId.value = downloaded.firstOrNull()?.id
            model = null // force the active client to rebuild with the new selection
        }
    }

    /**
     * Download a variant on-device via AICore, streaming live progress into [downloadState].
     * On success the model list is refreshed and the variant becomes the active selection.
     */
    suspend fun downloadModel(id: String) {
        val m = baseModels.find { it.id == id } ?: return
        _downloadState.value = ModelDownloadState.Downloading(id, 0L)
        try {
            val cfg = generationConfig {
                modelConfig = modelConfig {
                    releaseStage = m.releaseStage
                    preference = m.preference
                }
            }
            Generation.getClient(cfg).download().collect { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted ->
                        _downloadState.value = ModelDownloadState.Downloading(id, 0L)
                    is DownloadStatus.DownloadProgress ->
                        _downloadState.value = ModelDownloadState.Downloading(id, status.totalBytesDownloaded)
                    DownloadStatus.DownloadCompleted -> {
                        _downloadState.value = ModelDownloadState.Completed(id)
                        refreshAvailableModels()
                        selectModel(id)
                    }
                    is DownloadStatus.DownloadFailed ->
                        _downloadState.value = ModelDownloadState.Failed(id, status.e.message ?: "Download failed")
                    else -> { /* future states */ }
                }
            }
        } catch (t: Throwable) {
            _downloadState.value = ModelDownloadState.Failed(id, t.message ?: "Download error")
        }
    }

    /** Pick a downloaded variant as the active model for inference. */
    fun selectModel(id: String) {
        if (_selectedModelId.value == id) return
        _selectedModelId.value = id
        model = null // rebuild the client lazily with the chosen config
    }

    private fun obtainModel(): GenerativeModel {
        model?.let { return it }
        // Use the user-selected variant; default to the newest preview (Gemma 4) full model.
        val selected = _selectedModelId.value?.let { id -> _modelOptions.value.find { it.id == id } }
        val stage = selected?.releaseStage ?: ModelReleaseStage.PREVIEW
        val pref = selected?.preference ?: ModelPreference.FULL
        val config = generationConfig {
            modelConfig = modelConfig {
                releaseStage = stage
                preference = pref
            }
        }
        return Generation.getClient(config).also { model = it }
    }

    /**
     * @param useOnDeviceModel true  -> run the real Gemma 4 model on the NPU (falls back to
     *                                  offline templates if AICore/model is unavailable).
     *                         false -> use the offline educational templates directly.
     */
    fun generateContent(prompt: String, useOnDeviceModel: Boolean): Flow<String> = flow {
        if (!useOnDeviceModel) {
            delay(500)
            emit(buildOfflineResponse(prompt))
            return@flow
        }

        val gm = try {
            obtainModel()
        } catch (t: Throwable) {
            emit(fallbackBanner("AICore client unavailable: ${t.message}") + buildOfflineResponse(prompt))
            return@flow
        }

        // Is the on-device feature ready on this device?
        val status = gm.checkStatus()
        when (status) {
            FeatureStatus.UNAVAILABLE -> {
                emit(fallbackBanner("On-device Gemma is not available on this device (AICore preview not enrolled or unsupported hardware).") + buildOfflineResponse(prompt))
                return@flow
            }
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                emit("**[On-device Gemma 4 E2B · AICore]** Preparing the NPU model (first-run download)…")
                // download() streams progress; we just wait for it to finish/fail.
                gm.download().collect { /* progress states surfaced via AICore */ }
            }
            // FeatureStatus.AVAILABLE -> ready to go.
        }

        // Stream tokens from the NPU-backed model.
        val request = generateContentRequest(TextPart(buildPrimedPrompt(prompt))) {
            temperature = 0.4f
            topK = 40
            // AICore on-device models cap maxOutputTokens at 256.
            maxOutputTokens = 256
        }
        val acc = StringBuilder("**[On-device Gemma 4 E2B · AICore NPU]**\n\n")
        emit(acc.toString())
        gm.generateContentStream(request).collect { chunk ->
            val piece = chunk.candidates.firstOrNull()?.text ?: ""
            if (piece.isNotEmpty()) {
                acc.append(piece)
                emit(acc.toString())
            }
        }
    }.catch { t ->
        emit(fallbackBanner("On-device inference error: ${t.message}") + buildOfflineResponse(prompt))
    }.flowOn(Dispatchers.IO)

    // ---------------------------------------------------------------------------------------
    // Prompt priming + offline fallback (educational, sandboxed content)
    // ---------------------------------------------------------------------------------------

    private fun buildPrimedPrompt(userPrompt: String): String = """
        You are 'AI Security Assistant', an on-device cybersecurity tutor for a sandboxed,
        simulated penetration-testing lab. Explain penetration testing, CVEs, Metasploit
        modules, and active-session output in an educational, defensive, analytical manner
        using Markdown (headers, lists, code blocks). Never output real malicious shellcode.
        Frame everything as instructional/diagnostic, emphasizing mitigations and detection.

        Researcher request:
        $userPrompt
    """.trimIndent()

    private fun fallbackBanner(reason: String): String =
        "_[Falling back to offline lab brief — $reason]_\n\n"

    private fun buildOfflineResponse(prompt: String): String = when {
        prompt.contains("what to do next", ignoreCase = true) ||
            prompt.contains("recommend next steps", ignoreCase = true) -> """
            **[Operations Advisory · Offline Lab Brief]**

            ### Recommended Actions for Selected Scope:
            1. **Lateral Movement Audit**: host `10.150.21.12` is compromised via Session #1000 —
               use its Meterpreter interface to autoroute and scan `10.150.22.0/24`.
            2. **Credential Audit**: run `post/windows/gather/hashdump` to assess password strength
               and identify legacy NTLM reuse.
            3. **Redundant Listeners**: stand up a fallback listener on `8080` for resilience.
        """.trimIndent()

        prompt.contains("vulnerable", ignoreCase = true) -> """
            **[Vulnerability Audit · Offline Lab Brief]**

            - **10.150.21.12 (SEC-SRV-AD-SQL)** — SMB 445/tcp, MS17-010 (EternalBlue). Status: **Compromised** (Session #1000).
            - **10.150.21.5 (SEC-SRV-WEB-LINUX)** — Apache/Tomcat 80/tcp, weak `tomcat:tomcat` manager (WAR upload). Status: **Highly Vulnerable**.
            - **10.150.21.3 (CORE-GATEWAY)** — Cisco mgmt 23/443. Status: **Secured / Pivot Required**.
        """.trimIndent()

        prompt.contains("explain", ignoreCase = true) -> {
            val path = prompt.substringAfter("module:", "").substringBefore("\n").trim()
            getOfflineExplanation(path)
        }
        prompt.contains("suggest", ignoreCase = true) -> {
            val host = prompt.substringAfter("host:", "").substringBefore("\n").trim()
            val os = prompt.substringAfter("os:", "").substringBefore("\n").trim()
            val ports = prompt.substringAfter("ports:", "").substringBefore("\n").trim()
            getOfflineSuggestions(host, os, ports)
        }
        prompt.contains("console", ignoreCase = true) ||
            prompt.contains("session", ignoreCase = true) -> getOfflineConsoleAnalysis(prompt)

        else -> """
            **[Offline Lab Brief]**
            Your query: "$prompt"

            This response was produced by the bundled offline templates. To use the on-device
            Gemma 4 model on the NPU, run on an AICore-preview-enrolled device (Galaxy S25/S26).
        """.trimIndent()
    }

    private fun getOfflineExplanation(modulePath: String): String = when {
        modulePath.contains("eternalblue", ignoreCase = true) -> """
            ### Vulnerability Analysis: MS17-010 (EternalBlue)
            - **Type**: SMBv1 kernel pool overflow → unauthenticated RCE.
            - **Mechanism**: malformed multiplexed SMBv1 transactions corrupt the non-paged kernel pool.
            - **Impact**: SYSTEM-level execution with no credentials.

            ### Mitigations
            - Disable SMBv1: `Disable-WindowsOptionalFeature -Online -FeatureName SMB1Protocol`
            - Apply MS17-010 (KB4013389); restrict tcp/445 at the perimeter.
        """.trimIndent()
        modulePath.contains("tomcat", ignoreCase = true) -> """
            ### Vulnerability Analysis: Tomcat Manager WAR Upload
            - **Type**: insecure admin endpoint / weak credentials (`tomcat:tomcat`).
            - **Mechanism**: authenticated manager allows deploying a malicious `.war`.
            - **Impact**: JVM-level code execution (often `tomcat`/`www-data`).

            ### Mitigations
            - Strong creds for `manager-gui`/`manager-script`; bind the manager to localhost.
        """.trimIndent()
        else -> """
            ### Module Analysis
            - **Module**: ${modulePath.ifBlank { "(unspecified)" }}
            - **Goal**: structured checks for missing patches / exposed services.

            ### Best Practices
            - Obtain authorization; document CVEs; verify IDS/IPS detection of the test pattern.
        """.trimIndent()
    }

    private fun getOfflineSuggestions(hostIp: String, os: String, openServices: String): String = """
        ### Recommendations for $hostIp ($os)
        Open ports: `$openServices`

        1. **Recon**: confirm service banners with a focused port scan.
        2. **Pathway**: ${if (os.contains("windows", ignoreCase = true)) "Windows + 445 open → check MS17-010 (EternalBlue)." else "Linux web stack on 80 → check Tomcat manager upload / weak SSH keys."}
        3. **Defense exercise**: write a Snort rule that detects this banner/request before exploiting.
        4. **Evidence**: capture hashes/screenshots into the workspace portfolio.
    """.trimIndent()

    private fun getOfflineConsoleAnalysis(logs: String): String = """
        ### Log & Terminal Analysis
        - **Phase**: post-exploitation privilege capture.
        - **Observed**: Meterpreter staged, `getuid` → NT AUTHORITY\SYSTEM, SAM hashdump performed.
        - **Defensive takeaways**: UAC bypassed; legacy NTLM hashes present — enforce Kerberos
          and disable NTLM to block Pass-the-Hash pivots.
    """.trimIndent()
}
