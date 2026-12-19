package com.pomodoro.platform

import java.awt.Desktop
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

const val REPOSITORY_URL = "https://github.com/BharathKmalviya/Aggressive-Pomodoro"

fun openProjectPage(url: String) {
    val uri = URI(url)
    require(uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null &&
        (uri.path == "/BharathKmalviya/Aggressive-Pomodoro" ||
            uri.path.startsWith("/BharathKmalviya/Aggressive-Pomodoro/releases")))
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
        throw IOException("Could not open your browser. Visit $REPOSITORY_URL manually.")
    Desktop.getDesktop().browse(uri)
}

/** Called after the controller's final save, before the installer is started. */
fun backupBeforeUpdate(directory: Path, currentVersion: String, nextVersion: String): Path {
    val versionPattern = Regex("[0-9]+\\.[0-9]+\\.[0-9]+")
    require(versionPattern.matches(currentVersion) && versionPattern.matches(nextVersion))
    val source = directory.resolve("session.properties")
    if (!Files.isRegularFile(source)) throw IOException("Your session could not be backed up. Installation was not started.")
    val backups = Files.createDirectories(directory.resolve("backups"))
    val backup = Files.createTempFile(backups, "session-$currentVersion-to-$nextVersion-${System.currentTimeMillis()}-", ".properties")
    try {
        Files.copy(source, backup, StandardCopyOption.REPLACE_EXISTING)
        if (Files.mismatch(source, backup) != -1L) throw IOException("Session backup verification failed.")
        return backup
    } catch (error: Exception) {
        Files.deleteIfExists(backup)
        throw IOException("Your session could not be backed up. Installation was not started.", error)
    }
}

/**
 * Waits for this app to exit, runs Windows Installer with only a progress bar, then reopens the app.
 * It reopens after a cancelled or failed install too, so the user is never left without the app.
 * The installer sits in a user-writable folder, so it is hashed again after the wait and held with
 * read-only sharing until Windows Installer finishes; a changed file is not run.
 * Values travel as environment variables so paths are never parsed as script. No double quotes here:
 * Windows argument quoting would not preserve them.
 */
private val INSTALL_SCRIPT = listOf(
    "Wait-Process -Id (\$env:POMODORO_WAIT -split ',') -Timeout 60 -ErrorAction SilentlyContinue",
    "\$q = [char]34",
    "try { \$held = [IO.File]::Open(\$env:POMODORO_MSI, 'Open', 'Read', 'Read'); " +
        "\$hash = [Security.Cryptography.SHA256]::Create().ComputeHash(\$held); " +
        "if ([BitConverter]::ToString(\$hash).Replace('-', '') -eq \$env:POMODORO_SHA256) { " +
        "Start-Process -FilePath \$env:POMODORO_MSIEXEC -Wait " +
        "-ArgumentList ('/i ' + \$q + \$env:POMODORO_MSI + \$q + ' /passive /norestart') }; " +
        "\$held.Dispose() } catch {}",
    "if (\$env:POMODORO_APP) { Start-Process -FilePath \$env:POMODORO_APP }",
).joinToString("; ")

internal fun installHelper(powershell: Path, msiexec: Path, installer: Path, sha256: String, app: Path?,
    waitFor: List<Long>) =
    ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
        "-Command", INSTALL_SCRIPT).apply {
        val environment = environment()
        // A PowerShell 7 module path inherited from a terminal breaks Windows PowerShell's own modules.
        environment.keys.removeAll { it.equals("PSModulePath", ignoreCase = true) }
        environment["POMODORO_WAIT"] = waitFor.joinToString(",")
        environment["POMODORO_MSIEXEC"] = msiexec.toString()
        environment["POMODORO_MSI"] = installer.toAbsolutePath().toString()
        environment["POMODORO_APP"] = app?.toString().orEmpty()
        environment["POMODORO_SHA256"] = sha256
        redirectOutput(ProcessBuilder.Redirect.DISCARD)
        redirectError(ProcessBuilder.Redirect.DISCARD)
    }

fun launchWindowsInstaller(installer: Path, sha256: String) {
    if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true))
        throw IOException("This installer requires Windows.")
    if (!Files.isRegularFile(installer) || !installer.fileName.toString().endsWith(".msi"))
        throw IOException("The verified installer is missing. Download the update again.")
    val system = Path.of(System.getenv("SystemRoot") ?: "C:\\Windows", "System32")
    val current = ProcessHandle.current()
    // A packaged app is a launcher process plus a child of the same executable; both hold its files.
    val launcher = current.parent().filter { it.info().command() == current.info().command() }
    val waitFor = listOfNotNull(current.pid(), launcher.map { it.pid() }.orElse(null))
    try {
        installHelper(system.resolve("WindowsPowerShell\\v1.0\\powershell.exe"), system.resolve("msiexec.exe"),
            installer, sha256, System.getProperty("jpackage.app-path")?.let(Path::of), waitFor).start()
    } catch (error: Exception) {
        throw IOException("Windows Installer could not start. Your app is still open; try again.", error)
    }
}
