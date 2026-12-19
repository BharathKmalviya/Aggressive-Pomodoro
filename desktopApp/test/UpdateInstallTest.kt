package com.pomodoro.platform

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class UpdateInstallTest {
    @Test fun backupPreservesExactSavedBytesAndNeverReplacesEarlierBackup() {
        val directory = Files.createTempDirectory("pomodoro-update-backup")
        try {
            val source = directory.resolve("session.properties")
            Files.writeString(source, "version=3\ntask=Important work\n")
            val first = backupBeforeUpdate(directory, "0.2.0", "0.3.0")
            Files.writeString(source, "version=3\ntask=New progress\n")
            val second = backupBeforeUpdate(directory, "0.2.0", "0.3.0")
            assertNotEquals(first, second)
            assertEquals("version=3\ntask=Important work\n", Files.readString(first))
            assertEquals(Files.readString(source), Files.readString(second))
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun helperWaitsForTheAppThenInstallsQuietlyAndReopensEvenAfterACancel() =
        runHelper(changedAfterVerification = false)

    @Test fun helperSkipsAnInstallerChangedAfterVerificationAndStillReopens() =
        runHelper(changedAfterVerification = true)

    private fun runHelper(changedAfterVerification: Boolean) {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val directory = Files.createTempDirectory("pomodoro update helper")
        val system = Path.of(System.getenv("SystemRoot"), "System32")
        val running = ProcessBuilder(system.resolve("PING.EXE").toString(), "-n", "60", "127.0.0.1")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val arguments = directory.resolve("arguments.txt")
            val reopened = directory.resolve("reopened.txt")
            // Stands in for msiexec and reports the user's cancel (1602).
            val installerProgram = Files.writeString(directory.resolve("msiexec.cmd"),
                "@echo off\r\necho %*> \"%~dp0arguments.txt\"\r\nexit /b 1602\r\n")
            val app = Files.writeString(directory.resolve("app.cmd"),
                "@echo off\r\necho open> \"%~dp0reopened.txt\"\r\nexit\r\n")
            val msi = Files.writeString(directory.resolve("Aggressive Pomodoro.msi"), "verified installer")
            val sha256 = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(msi))
                .joinToString("") { "%02x".format(it) }
            val helper = installHelper(system.resolve("WindowsPowerShell\\v1.0\\powershell.exe"),
                installerProgram, msi, sha256, app, listOf(running.pid())).start()

            assertFalse(helper.waitFor(3, TimeUnit.SECONDS), "helper must wait for the running app")
            assertFalse(Files.exists(arguments))
            if (changedAfterVerification) Files.writeString(msi, "swapped while the app was closing")
            running.destroy()
            assertTrue(helper.waitFor(60, TimeUnit.SECONDS))
            if (changedAfterVerification) assertFalse(Files.exists(arguments), "a changed installer must not run")
            else assertEquals("/i \"${msi.toAbsolutePath()}\" /passive /norestart",
                Files.readString(arguments).trim())
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            while (!Files.exists(reopened) && System.nanoTime() < deadline) Thread.sleep(100)
            assertTrue(Files.exists(reopened), "the app must reopen")
        } finally {
            running.destroyForcibly()
            directory.toFile().deleteRecursively()
        }
    }

    @Test fun missingSavedStateBlocksInstallPreparation() {
        val directory = Files.createTempDirectory("pomodoro-update-backup-missing")
        try { assertFailsWith<IOException> { backupBeforeUpdate(directory, "0.2.0", "0.3.0") } }
        finally { directory.toFile().deleteRecursively() }
    }
}
