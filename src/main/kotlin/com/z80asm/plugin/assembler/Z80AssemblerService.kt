package com.z80asm.plugin.assembler

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.util.Alarm
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Service(Service.Level.PROJECT)
class Z80AssemblerService(private val project: Project) : Disposable {

    private val LOG = Logger.getInstance(Z80AssemblerService::class.java)

    private val lineCache = ConcurrentHashMap<VirtualFile, Map<Int, Z80LineHex>>()
    private val debounceAlarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)

    @Volatile
    private var cachedAvailability: Boolean? = null

    @Volatile
    private var cachedVersion: String? = null

    @Volatile
    private var lastAvailabilityCheckTime: Long = 0

    private val listeners = mutableListOf<() -> Unit>()

    fun addAssemblyListener(listener: () -> Unit) {
        synchronized(listeners) {
            listeners.add(listener)
        }
    }

    fun removeAssemblyListener(listener: () -> Unit) {
        synchronized(listeners) {
            listeners.remove(listener)
        }
    }

    private fun notifyListeners() {
        val copy = synchronized(listeners) { listeners.toList() }
        for (l in copy) {
            try {
                l.invoke()
            } catch (e: Throwable) {
                LOG.warn("Error notifying assembly listener", e)
            }
        }
    }

    fun getExecutablePath(): String {
        val settings = Z80ProjectSettings.getInstance(project)
        val path = settings.z80asmPath.trim()
        return if (path.isEmpty()) "z80asm" else path
    }

    fun isAvailable(forceCheck: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        val currentCached = cachedAvailability
        if (!forceCheck && currentCached != null && (now - lastAvailabilityCheckTime < 5000)) {
            return currentCached
        }

        val available = checkAvailability()
        cachedAvailability = available
        lastAvailabilityCheckTime = now
        return available
    }

    fun getAssemblerVersion(forceCheck: Boolean = false): String? {
        if (forceCheck || cachedVersion == null) {
            isAvailable(forceCheck = true)
        }
        return cachedVersion
    }

    fun resetAvailabilityCache() {
        cachedAvailability = null
        cachedVersion = null
        lastAvailabilityCheckTime = 0
    }

    private fun checkAvailability(): Boolean {
        val exe = getExecutablePath()
        return try {
            val pb = ProcessBuilder(exe, "-V")
            pb.redirectErrorStream(true)
            val process = pb.start()
            val output = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false
            }

            val exitCode = process.exitValue()
            if (exitCode == 0 || output.contains("z80", ignoreCase = true) || output.contains("version", ignoreCase = true)) {
                cachedVersion = output.lines().firstOrNull { it.isNotBlank() }?.trim() ?: "z80asm"
                true
            } else {
                false
            }
        } catch (e: Exception) {
            cachedVersion = null
            false
        }
    }

    fun getLineHex(file: VirtualFile, lineIndex: Int): Z80LineHex? {
        return lineCache[file]?.get(lineIndex)
    }

    fun getFileLines(file: VirtualFile): Map<Int, Z80LineHex>? {
        return lineCache[file]
    }

    fun clearCache() {
        lineCache.clear()
    }

    fun clearCacheForFile(file: VirtualFile) {
        lineCache.remove(file)
    }

    fun requestAssembly(file: VirtualFile, content: String, delayMs: Int = 300) {
        if (!Z80ProjectSettings.getInstance(project).enableGutter) return
        if (!isAvailable()) return

        if (delayMs <= 0) {
            ApplicationManager.getApplication().executeOnPooledThread {
                assembleNow(file, content)
            }
        } else {
            debounceAlarm.cancelAllRequests()
            debounceAlarm.addRequest({
                assembleNow(file, content)
            }, delayMs)
        }
    }

    fun assembleNow(file: VirtualFile, content: String): Map<Int, Z80LineHex> {
        val settings = Z80ProjectSettings.getInstance(project)
        if (!settings.enableGutter || !isAvailable()) {
            return emptyMap()
        }

        val result = executeZ80asm(file, content)
        if (result.isNotEmpty()) {
            lineCache[file] = result
        }

        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) {
                notifyListeners()
            }
        }

        return result
    }

    fun getTopVirtualFile(file: VirtualFile?): VirtualFile? {
        val configured = Z80ProjectSettings.getInstance(project).getMainVirtualFile()
        if (configured != null && configured.isValid) {
            return configured
        }

        if (file == null) return null

        val psiFile = ApplicationManager.getApplication().runReadAction<PsiFile?> {
            if (project.isDisposed) null else PsiManager.getInstance(project).findFile(file)
        }

        val topPsi = ApplicationManager.getApplication().runReadAction<PsiFile?> {
            if (project.isDisposed) null else Z80SymbolResolver.findTopFile(project, psiFile)
        }

        return topPsi?.virtualFile ?: file
    }

    private fun executeZ80asm(file: VirtualFile, content: String): Map<Int, Z80LineHex> {
        val topFile = getTopVirtualFile(file) ?: file

        val isRealLocalTopFile = topFile.isInLocalFileSystem && topFile.canonicalPath != null && File(topFile.canonicalPath!!).exists()

        // If topFile is different from file, ensure unsaved documents are saved
        // so that z80asm reads the updated included files from disk
        if (topFile != file && isRealLocalTopFile) {
            ApplicationManager.getApplication().invokeLater {
                if (!project.isDisposed) {
                    FileDocumentManager.getInstance().saveAllDocuments()
                }
            }
        }

        return if (topFile == file && isRealLocalTopFile) {
            executeZ80asmDirect(file, content)
        } else {
            val topResult = executeZ80asmTopFile(topFile, file, content)
            if (topResult.isNotEmpty() || lineCache.containsKey(file)) {
                lineCache[file] ?: topResult
            } else {
                // Fallback to direct assembly if top file compilation failed or didn't produce lines for file
                executeZ80asmDirect(file, content)
            }
        }
    }

    private fun executeZ80asmDirect(file: VirtualFile, content: String): Map<Int, Z80LineHex> {
        val exe = getExecutablePath()
        val command = mutableListOf(exe)

        // Include directory of the file
        val fileParent = file.parent
        if (fileParent != null && fileParent.isInLocalFileSystem) {
            fileParent.canonicalPath?.let { parentPath ->
                if (File(parentPath).exists()) {
                    command.add("-I")
                    command.add(parentPath)
                }
            }
        }

        // Include project base path if different
        val basePath = project.basePath
        if (basePath != null && File(basePath).exists() && basePath != fileParent?.canonicalPath) {
            command.add("-I")
            command.add(basePath)
        }

        command.add("--list=-")
        command.add("-o")
        command.add("/dev/null")
        command.add("-")

        return try {
            val pb = ProcessBuilder(command)
            if (fileParent != null && fileParent.isInLocalFileSystem && fileParent.canonicalPath != null) {
                val dir = File(fileParent.canonicalPath!!)
                if (dir.exists() && dir.isDirectory) {
                    pb.directory(dir)
                }
            } else if (basePath != null && File(basePath).exists()) {
                val dir = File(basePath)
                if (dir.exists() && dir.isDirectory) {
                    pb.directory(dir)
                }
            }

            pb.redirectErrorStream(true)
            val process = pb.start()

            // Feed content to stdin
            process.outputStream.use { os ->
                OutputStreamWriter(os, StandardCharsets.UTF_8).use { writer ->
                    writer.write(content)
                    writer.flush()
                }
            }

            val output = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val completed = process.waitFor(3, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                return emptyMap()
            }

            val multi = Z80ListingParser.parseListingMultiFile(output, file.name)
            updateCacheFromMultiFileListing(multi, file)
            lineCache[file] ?: Z80ListingParser.parseListing(output, file.name)
        } catch (e: Exception) {
            LOG.warn("Failed to execute direct z80asm for ${file.name}", e)
            emptyMap()
        }
    }

    private fun executeZ80asmTopFile(topFile: VirtualFile, targetFile: VirtualFile, targetContent: String? = null): Map<Int, Z80LineHex> {
        val exe = getExecutablePath()
        val command = mutableListOf(exe)

        var tempDir: File? = null
        try {
            val isRealLocalFile = topFile.isInLocalFileSystem && topFile.canonicalPath != null && File(topFile.canonicalPath!!).exists()
            val (topFilePath, topDir) = if (isRealLocalFile) {
                val fileDir = topFile.parent?.canonicalPath?.let { File(it) }
                topFile.canonicalPath!! to fileDir
            } else {
                // In-memory or non-local VFS (e.g. test fixture, scratch file): dump files to temporary directory
                val dir = FileUtil.createTempDirectory("z80asm_project", null)
                tempDir = dir
                val allFiles = ApplicationManager.getApplication().runReadAction<List<VirtualFile>> {
                    if (project.isDisposed) emptyList() else Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)
                }
                val filesToDump = mutableSetOf<VirtualFile>()
                filesToDump.add(topFile)
                filesToDump.add(targetFile)
                topFile.parent?.children?.filter { Z80SymbolResolver.isZ80VirtualFile(it) }?.let { filesToDump.addAll(it) }
                targetFile.parent?.children?.filter { Z80SymbolResolver.isZ80VirtualFile(it) }?.let { filesToDump.addAll(it) }
                filesToDump.addAll(allFiles)

                for (vf in filesToDump) {
                    val dest = File(dir, vf.name)
                    dest.parentFile?.mkdirs()
                    val text = if (vf == targetFile && targetContent != null) {
                        targetContent
                    } else {
                        ApplicationManager.getApplication().runReadAction<String> {
                            if (project.isDisposed) "" else (PsiManager.getInstance(project).findFile(vf)?.text ?: "")
                        }
                    }
                    dest.writeText(text, StandardCharsets.UTF_8)
                }
                File(dir, topFile.name).absolutePath to dir
            }

            if (topDir != null && topDir.exists() && topDir.isDirectory) {
                command.add("-I")
                command.add(topDir.absolutePath)
            }

            val targetParent = targetFile.parent
            if (targetParent != null && targetParent.isInLocalFileSystem && targetParent.canonicalPath != null && targetParent.canonicalPath != topDir?.absolutePath && File(targetParent.canonicalPath!!).exists()) {
                command.add("-I")
                command.add(targetParent.canonicalPath!!)
            }

            val basePath = project.basePath
            if (basePath != null && File(basePath).exists() && basePath != topDir?.absolutePath && basePath != targetParent?.canonicalPath) {
                command.add("-I")
                command.add(basePath)
            }

            command.add("--list=-")
            command.add("-o")
            command.add("/dev/null")
            command.add(topFilePath)

            val pb = ProcessBuilder(command)
            if (topDir != null && topDir.exists() && topDir.isDirectory) {
                pb.directory(topDir)
            } else if (basePath != null && File(basePath).exists()) {
                val dir = File(basePath)
                if (dir.exists() && dir.isDirectory) {
                    pb.directory(dir)
                }
            }

            pb.redirectErrorStream(true)
            val process = pb.start()

            val output = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val completed = process.waitFor(3, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                return emptyMap()
            }
            if (process.exitValue() != 0) {
                LOG.warn("z80asm exited with ${process.exitValue()}: $output")
            }

            val multi = Z80ListingParser.parseListingMultiFile(output, topFile.name)
            updateCacheFromMultiFileListing(multi, topFile, targetFile)
            return lineCache[targetFile] ?: emptyMap()
        } catch (e: Exception) {
            LOG.warn("Failed to execute z80asm on top file ${topFile.name}", e)
            return emptyMap()
        } finally {
            tempDir?.deleteRecursively()
        }
    }

    private fun updateCacheFromMultiFileListing(
        multiFileMap: Map<String, Map<Int, Z80LineHex>>,
        primaryFile: VirtualFile,
        targetFile: VirtualFile? = null
    ) {
        val allProjectFiles = ApplicationManager.getApplication().runReadAction<List<VirtualFile>> {
            if (project.isDisposed) emptyList() else Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)
        }
        val candidateFiles = mutableSetOf<VirtualFile>()
        candidateFiles.add(primaryFile)
        if (targetFile != null) {
            candidateFiles.add(targetFile)
        }
        candidateFiles.addAll(allProjectFiles)

        for ((rawFileName, linesMap) in multiFileMap) {
            if (linesMap.isEmpty()) continue

            if (rawFileName == "-" || rawFileName == "stdin") {
                lineCache[primaryFile] = linesMap
                continue
            }

            val cleanName = rawFileName.trim().replace('\\', '/')
            val normName = cleanName.substringAfterLast('/')

            val matchedVf = candidateFiles.find { vf ->
                vf.path.equals(rawFileName, ignoreCase = true) ||
                vf.canonicalPath?.equals(rawFileName, ignoreCase = true) == true ||
                vf.path.endsWith("/$cleanName", ignoreCase = true) ||
                vf.name.equals(normName, ignoreCase = true)
            }

            if (matchedVf != null) {
                lineCache[matchedVf] = linesMap
            } else if (normName.equals(primaryFile.name, ignoreCase = true)) {
                lineCache[primaryFile] = linesMap
            }
        }
    }

    override fun dispose() {
        debounceAlarm.cancelAllRequests()
        lineCache.clear()
        synchronized(listeners) {
            listeners.clear()
        }
    }

    companion object {
        fun getInstance(project: Project): Z80AssemblerService {
            return project.getService(Z80AssemblerService::class.java)
        }
    }
}
