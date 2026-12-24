package com.omnidroid.ide.compiler

import android.content.Context

/**
 * Compatibility facade preserving the `BuildOrchestrator` symbol across UI/ViewModels
 * while executing the full CodeAssist-Pro [BuildManager] architecture (`BuildDirManager`,
 * `ToolchainManager`, `PluginLoader`, `CompilerService`, `D8R8Dexer`, `APKSigner`, `APKInstaller`).
 */
class BuildOrchestrator(context: Context) : BuildManager(context)
