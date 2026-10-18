package com.z80asm.plugin.assembler

import com.intellij.openapi.diagnostic.Logger
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class Z80AssemblyResult(
    val labelAddresses: Map<String, Int>,
    val errors: List<String>,
    val isSuccessful: Boolean,
    val sourceFile: String?
)

object Z80AssemblerService {

    private val LOG = Logger.getInstance(Z80AssemblerService::class.java)

    private val LABEL_EQU_PATTERN = Pattern.compile(
        """^([A-Za-z0-9_.]+):\s+equ\s+\$([0-9A-Fa-f]+)"""
    )

    fun findExecutable(configuredPath: String? = null): String? {
        val path = configuredPath?.trim()
        if (!path.isNullOrEmpty()) {
            val file = File(path)
            if (file.isAbsolute && file.canExecute()) return file.absolutePath
            if (isExecutableInPath(path)) return path
        }

        // Standard fallback locations across Linux, macOS, and Windows
        val candidates = listOf(
            "z80asm",
            "/usr/bin/z80asm",
            "/usr/local/bin/z80asm",
            "/opt/homebrew/bin/z80asm",
            "C:\\z80asm\\z80asm.exe"
        )
        for (cand in candidates) {
            val f = File(cand)
            if (f.isAbsolute && f.canExecute()) return f.absolutePath
            if (isExecutableInPath(cand)) return cand
        }

        return null
    }

    private fun isExecutableInPath(command: String): Boolean {
        return try {
            val process = ProcessBuilder(command, "-h").start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (finished) {
                process.destroy()
                true
            } else {
                process.destroyForcibly()
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun parseLabelOutput(stdout: String): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        for (line in stdout.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val matcher = LABEL_EQU_PATTERN.matcher(trimmed)
            if (matcher.find()) {
                val label = matcher.group(1).trim()
                val hexStr = matcher.group(2).trim()
                try {
                    val address = hexStr.toInt(16)
                    map[label] = address
                } catch (e: NumberFormatException) {
                    LOG.debug("Unable to parse hex address: $hexStr for label: $label")
                }
            }
        }
        return map
    }

    fun assembleFile(
        mainFile: File,
        includeDirs: List<File> = emptyList(),
        executablePath: String? = null,
        timeoutSeconds: Long = 5
    ): Z80AssemblyResult {
        val exec = findExecutable(executablePath)
            ?: return Z80AssemblyResult(
                labelAddresses = emptyMap(),
                errors = listOf("z80asm executable not found"),
                isSuccessful = false,
                sourceFile = mainFile.name
            )

        if (!mainFile.exists() || !mainFile.isFile) {
            return Z80AssemblyResult(
                labelAddresses = emptyMap(),
                errors = listOf("Main assembly file does not exist: ${mainFile.absolutePath}"),
                isSuccessful = false,
                sourceFile = mainFile.name
            )
        }

        var tempBin: File? = null
        try {
            tempBin = File.createTempFile("z80asm_out", ".bin").apply { deleteOnExit() }

            val commandList = mutableListOf(
                exec,
                "-L",
                mainFile.absolutePath,
                "-o",
                tempBin.absolutePath
            )

            for (inc in includeDirs) {
                if (inc.exists() && inc.isDirectory) {
                    commandList.add("-I")
                    commandList.add(inc.absolutePath)
                }
            }

            val pb = ProcessBuilder(commandList)
            pb.directory(mainFile.parentFile ?: File("."))

            val process = pb.start()
            val stdout = process.inputStream.bufferedReader().readText()
            val stderr = process.errorStream.bufferedReader().readText()
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)

            if (!finished) {
                process.destroyForcibly()
                return Z80AssemblyResult(
                    labelAddresses = emptyMap(),
                    errors = listOf("z80asm execution timed out after $timeoutSeconds seconds"),
                    isSuccessful = false,
                    sourceFile = mainFile.name
                )
            }

            val exitCode = process.exitValue()
            val combinedOutput = "$stdout\n$stderr"
            val labelMap = parseLabelOutput(combinedOutput)
            val errorLines = stderr.lines().filter { line ->
                val trimmed = line.trim()
                trimmed.contains("error:", ignoreCase = true) || trimmed.contains("fatal:", ignoreCase = true)
            }

            return Z80AssemblyResult(
                labelAddresses = labelMap,
                errors = errorLines,
                isSuccessful = exitCode == 0 || (labelMap.isNotEmpty() && errorLines.isEmpty()),
                sourceFile = mainFile.name
            )
        } catch (e: Exception) {
            LOG.warn("Error running z80asm: ${e.message}", e)
            return Z80AssemblyResult(
                labelAddresses = emptyMap(),
                errors = listOf("Failed to execute z80asm: ${e.message}"),
                isSuccessful = false,
                sourceFile = mainFile.name
            )
        } finally {
            tempBin?.delete()
        }
    }
}
