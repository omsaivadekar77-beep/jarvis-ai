package com.jarvis.ai.termux

/** A script JARVIS is allowed to run. Only these fixed files can ever execute. */
data class TermuxScript(
    val id: String,
    val title: String,
    val aliases: List<String>,
    val fileName: String,
    val description: String
)

object TermuxScripts {

    const val TERMUX_HOME = "/data/data/com.termux/files/home"

    val STATUS = TermuxScript(
        id = "status",
        title = "status",
        aliases = listOf("status", "system status", "health", "system"),
        fileName = "status.sh",
        description = "Time, uptime and memory"
    )

    val STORAGE = TermuxScript(
        id = "storage",
        title = "storage",
        aliases = listOf("storage", "disk", "disk space"),
        fileName = "storage.sh",
        description = "Free space in the Termux home folder"
    )

    val PACKAGES = TermuxScript(
        id = "packages",
        title = "packages",
        aliases = listOf("packages", "installed packages"),
        fileName = "packages.sh",
        description = "Number of Termux packages installed"
    )

    val ALL = listOf(STATUS, STORAGE, PACKAGES)

    fun find(query: String): TermuxScript? {
        val q = query.trim().lowercase()
        return ALL.firstOrNull { q == it.id || q in it.aliases }
    }

    fun pathOf(script: TermuxScript): String = "$TERMUX_HOME/jarvis-scripts/${script.fileName}"

    /** Pasted into Termux once. Creates the approved scripts and enables external app commands. */
    val SETUP_COMMANDS = """
pkg update -y && pkg install -y procps coreutils
mkdir -p ~/.termux ~/jarvis-scripts
touch ~/.termux/termux.properties
grep -q "allow-external-apps" ~/.termux/termux.properties || echo "allow-external-apps = true" >> ~/.termux/termux.properties
termux-reload-settings
cat > ~/jarvis-scripts/status.sh <<'JARVIS'
#!/data/data/com.termux/files/usr/bin/bash
echo "Time: $(date '+%d %b %Y, %H:%M')"
echo "Uptime: $(uptime -p 2>/dev/null || uptime)"
free -m 2>/dev/null | head -2
JARVIS
cat > ~/jarvis-scripts/storage.sh <<'JARVIS'
#!/data/data/com.termux/files/usr/bin/bash
echo "Storage for Termux home:"
df -h ~ 2>/dev/null | tail -1
JARVIS
cat > ~/jarvis-scripts/packages.sh <<'JARVIS'
#!/data/data/com.termux/files/usr/bin/bash
echo "Installed packages: $(dpkg --get-selections 2>/dev/null | grep -c 'install$')"
JARVIS
chmod +x ~/jarvis-scripts/*.sh
echo "JARVIS scripts are ready."
""".trimIndent()
}
