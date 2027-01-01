package com.mojieniko.mygomusic.tv.core.plugin

import com.dokar.quickjs.QuickJs
import com.mojieniko.mygomusic.tv.core.model.SourceError
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 1:1 移植自 Apple 端 `PluginModuleTranspiler`：
 * - 独立隔离的 `TypeScriptStripper`（加载 `MyGoTypeScript.js`，无 host / 无网络）
 * - 词法掩码 + ESM import/export 安全重写
 * - 本地相对模块打包（防路径穿越、循环引用 `__requireLocal`、`.json` 导入、`.js` -> `.ts/.mts` 回退）
 * - `.transpiled-cache-v2.json` 磁盘指纹缓存
 */
object PluginModuleTranspiler {
    private const val CACHE_VERSION = 6
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    var typeScriptProgramProvider: (() -> String?)? = null

    @Serializable
    data class TranspiledModule(
        val code: String,
        val exports: Set<String>
    )

    @Serializable
    private data class FileStamp(
        val relativePath: String,
        val mtimeMillis: Long,
        val size: Long
    )

    @Serializable
    private data class CachedBundle(
        val version: Int,
        val entryPath: String,
        val files: List<FileStamp>,
        val module: TranspiledModule
    )

    private class TypeScriptStripper {
        private var engine: QuickJs? = null

        fun strip(text: String): String {
            val program = typeScriptProgramProvider?.invoke()
                ?: throw SourceError.Message("TypeScript compiler (MyGoTypeScript.js) is unavailable")
            val qjs = engine ?: QuickJs.create(kotlinx.coroutines.Dispatchers.Default).also { instance ->
                runBlocking {
                    instance.evaluate<Any?>(program)
                }
                engine = instance
            }
            return runBlocking {
                val escaped = json.encodeToString(text)
                qjs.evaluate<String>("MyGoTypeScript.strip($escaped)")
            }
        }

        fun close() {
            engine?.close()
            engine = null
        }
    }

    fun transpile(source: String, isTypeScript: Boolean = false): TranspiledModule {
        val stripped = if (isTypeScript) {
            val stripper = TypeScriptStripper()
            try {
                stripper.strip(source)
            } catch (_: Throwable) {
                source
            } finally {
                stripper.close()
            }
        } else {
            source
        }
        val rewritten = rewriteESM(stripped, isRoot = true, moduleResolver = null)
        val footer = buildExportFooter(rewritten, "globalThis.__exports")
        val finalCode = "(function() {\nglobalThis.__exports = globalThis.__exports || {};\n" +
            rewritten.code + "\n" + footer + "\n})();"
        return TranspiledModule(finalCode, rewritten.exports)
    }

    fun bundleEntryCached(entryFile: File, pluginDir: File, cacheFile: File): TranspiledModule {
        val canonicalRoot = pluginDir.canonicalFile
        val canonicalEntry = entryFile.canonicalFile
        if (!isInsideDirectory(canonicalEntry, canonicalRoot)) {
            throw SourceError.Message("main must reside inside plugin directory")
        }
        val rootPrefix = canonicalRoot.path.let { if (it.endsWith("/")) it else "$it/" }
        val entryRel = canonicalEntry.path.removePrefix(rootPrefix)
        val stamps = collectStamps(canonicalRoot, rootPrefix)
        if (stamps.isNotEmpty() && cacheFile.isFile) {
            try {
                val cached = json.decodeFromString<CachedBundle>(cacheFile.readText(Charsets.UTF_8))
                if (cached.version == CACHE_VERSION && cached.entryPath == entryRel && cached.files == stamps) {
                    return cached.module
                }
            } catch (_: Exception) {
            }
        }
        val compiled = bundleEntry(canonicalEntry, canonicalRoot)
        if (stamps.isNotEmpty()) {
            try {
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(
                    json.encodeToString(CachedBundle(CACHE_VERSION, entryRel, stamps, compiled)),
                    Charsets.UTF_8
                )
            } catch (_: Exception) {
            }
        }
        return compiled
    }

    fun bundleEntry(entryFile: File, pluginDir: File): TranspiledModule {
        val canonicalRoot = pluginDir.canonicalFile
        val canonicalEntry = entryFile.canonicalFile
        if (!isInsideDirectory(canonicalEntry, canonicalRoot)) {
            throw SourceError.Message("main must reside inside plugin directory")
        }
        val stripper = TypeScriptStripper()
        val moduleIdMap = HashMap<String, String>()
        val factories = mutableListOf<String>()
        var nextId = 0

        fun readModule(file: File): String {
            val raw = file.readText(Charsets.UTF_8)
            return when (file.extension.lowercase()) {
                "ts", "mts", "tsx" -> stripper.strip(raw)
                else -> raw
            }
        }

        fun compileDep(file: File): String {
            val resolved = file.canonicalFile
            if (!isInsideDirectory(resolved, canonicalRoot)) {
                throw SourceError.Message("import escapes plugin directory: ${file.name}")
            }
            moduleIdMap[resolved.path]?.let { return it }
            val modId = "__mod_${nextId++}"
            moduleIdMap[resolved.path] = modId

            if (resolved.extension.lowercase() == "json") {
                val rawJson = resolved.readText(Charsets.UTF_8)
                factories.add(
                    """
                    __factories["$modId"] = function(__modExports) {
                        __modExports.default = $rawJson;
                        if (__modExports.default && typeof __modExports.default === 'object' && !Array.isArray(__modExports.default)) {
                            Object.assign(__modExports, __modExports.default);
                        }
                    };
                    """.trimIndent()
                )
                return modId
            }

            val stripped = readModule(resolved)
            val currentDir = resolved.parentFile ?: canonicalRoot
            val rewritten = rewriteESM(stripped, isRoot = false) { spec ->
                val target = resolveLocalModule(spec, currentDir, canonicalRoot) ?: return@rewriteESM null
                compileDep(target)
            }
            val footer = buildExportFooter(rewritten, "__modExports")
            factories.add(
                "__factories[\"$modId\"] = function(__modExports) {\n${rewritten.code}\n$footer\n};"
            )
            return modId
        }

        return try {
            val strippedEntry = readModule(canonicalEntry)
            val entryDir = canonicalEntry.parentFile ?: canonicalRoot
            val entryRewritten = rewriteESM(strippedEntry, isRoot = true) { spec ->
                val target = resolveLocalModule(spec, entryDir, canonicalRoot) ?: return@rewriteESM null
                compileDep(target)
            }
            val footer = buildExportFooter(entryRewritten, "globalThis.__exports")
            val prelude = if (factories.isEmpty()) {
                ""
            } else {
                """
                var __factories = {};
                var __cache = {};
                function __requireLocal(id) {
                    if (__cache[id]) return __cache[id];
                    var exp = {};
                    __cache[id] = exp;
                    if (__factories[id]) __factories[id](exp);
                    return exp;
                }
                ${factories.joinToString("\n")}
                """.trimIndent()
            }
            val finalCode = "(function() {\nglobalThis.__exports = globalThis.__exports || {};\n$prelude\n${entryRewritten.code}\n$footer\n})();"
            TranspiledModule(finalCode, entryRewritten.exports)
        } finally {
            stripper.close()
        }
    }

    private fun isInsideDirectory(file: File, root: File): Boolean {
        val rootPath = root.path.let { if (it.endsWith("/")) it else "$it/" }
        return file.path == root.path || file.path.startsWith(rootPath)
    }

    private fun collectStamps(root: File, rootPrefix: String): List<FileStamp> {
        val watched = setOf("js", "mjs", "cjs", "ts", "mts", "tsx", "json")
        return root.walkTopDown()
            .onEnter { dir -> !dir.name.startsWith(".") || dir == root }
            .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in watched }
            .map { file ->
                val rel = file.canonicalPath.removePrefix(rootPrefix)
                FileStamp(rel, file.lastModified(), file.length())
            }
            .sortedBy { it.relativePath }
            .toList()
    }

    private fun resolveLocalModule(spec: String, dir: File, root: File): File? {
        if (!spec.startsWith("./") && !spec.startsWith("../") && !spec.startsWith("/")) {
            return null
        }
        val base = if (spec.startsWith("/")) File(root, spec.drop(1)) else File(dir, spec)
        val ext = base.extension.lowercase()
        val candidates = mutableListOf(base)
        if (ext == "js" || ext == "mjs") {
            val noExt = base.path.removeSuffix(".$ext")
            candidates.add(File("$noExt.ts"))
            candidates.add(File("$noExt.mts"))
            candidates.add(File("$noExt.js"))
            candidates.add(File("$noExt.mjs"))
        } else if (ext.isEmpty()) {
            for (suf in listOf("ts", "js", "mjs", "json")) candidates.add(File("${base.path}.$suf"))
            for (idx in listOf("index.ts", "index.js", "index.mjs")) candidates.add(File(base, idx))
        }
        for (cand in candidates) {
            if (cand.isFile) {
                val resolved = cand.canonicalFile
                if (!isInsideDirectory(resolved, root)) {
                    throw SourceError.Message("import escapes plugin directory: $spec")
                }
                return resolved
            }
        }
        throw SourceError.Message("Cannot find module '$spec'")
    }

    private data class ESMRewriteResult(
        val code: String,
        val exports: Set<String>,
        val localBindings: Set<String>,
        val aliasAssignments: List<String>
    )

    private fun buildExportFooter(rewritten: ESMRewriteResult, targetObj: String): String {
        val sb = StringBuilder()
        for (name in rewritten.localBindings.sorted()) {
            sb.append("if (typeof ").append(name).append(" !== 'undefined') { ")
                .append(targetObj).append("[\"").append(name).append("\"] = ").append(name).append("; }\n")
        }
        for (assign in rewritten.aliasAssignments) {
            sb.append(assign.replace("globalThis.__exports", targetObj)).append('\n')
        }
        return sb.toString()
    }

    /**
     * 简易词法掩码：标记每个字符是否处于可执行代码区（排除字符串、注释、模板纯文本）。
     */
    private fun computeCodeMask(source: String): BooleanArray {
        val n = source.length
        val isCode = BooleanArray(n) { true }
        var state = 0 // 0=code, 1=single, 2=double, 3=lineComment, 4=blockComment, 5=template
        val templateBraces = ArrayDeque<Int>()
        var braceDepth = 0
        var i = 0
        while (i < n) {
            val c = source[i]
            val next = if (i + 1 < n) source[i + 1] else '\u0000'
            when (state) {
                0 -> when {
                    c == '/' && next == '/' -> { isCode[i] = false; isCode[i + 1] = false; state = 3; i += 2; continue }
                    c == '/' && next == '*' -> { isCode[i] = false; isCode[i + 1] = false; state = 4; i += 2; continue }
                    c == '\'' -> { isCode[i] = false; state = 1 }
                    c == '"' -> { isCode[i] = false; state = 2 }
                    c == '`' -> { isCode[i] = false; state = 5 }
                    templateBraces.isNotEmpty() && c == '{' -> braceDepth++
                    templateBraces.isNotEmpty() && c == '}' -> {
                        if (braceDepth == templateBraces.last()) {
                            templateBraces.removeLast()
                            braceDepth--
                            isCode[i] = false
                            state = 5
                        } else {
                            braceDepth = (braceDepth - 1).coerceAtLeast(0)
                        }
                    }
                }
                1 -> {
                    isCode[i] = false
                    if (c == '\\' && i + 1 < n) { isCode[i + 1] = false; i += 2; continue }
                    if (c == '\'' || c == '\n') state = 0
                }
                2 -> {
                    isCode[i] = false
                    if (c == '\\' && i + 1 < n) { isCode[i + 1] = false; i += 2; continue }
                    if (c == '"' || c == '\n') state = 0
                }
                3 -> {
                    isCode[i] = false
                    if (c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029') state = 0
                }
                4 -> {
                    isCode[i] = false
                    if (c == '*' && next == '/') { isCode[i + 1] = false; state = 0; i += 2; continue }
                }
                5 -> {
                    isCode[i] = false
                    if (c == '\\' && i + 1 < n) { isCode[i + 1] = false; i += 2; continue }
                    if (c == '$' && next == '{') {
                        isCode[i + 1] = false
                        braceDepth++
                        templateBraces.addLast(braceDepth)
                        state = 0
                        i += 2
                        continue
                    }
                    if (c == '`') state = 0
                }
            }
            i++
        }
        return isCode
    }

    private fun rewriteESM(
        source: String,
        isRoot: Boolean,
        moduleResolver: ((String) -> String?)?
    ): ESMRewriteResult {
        var working = source
        val exports = LinkedHashSet<String>()
        val localBindings = LinkedHashSet<String>()
        val aliasAssignments = mutableListOf<String>()
        val targetObj = if (isRoot) "globalThis.__exports" else "__modExports"

        fun applySafe(pattern: String, opts: Set<RegexOption> = emptySet(), transform: (MatchResult) -> String?) {
            val regex = Regex(pattern, opts)
            val mask = computeCodeMask(working)
            val matches = regex.findAll(working).toList()
            if (matches.isEmpty()) return
            val sb = StringBuilder(working)
            for (m in matches.asReversed()) {
                var probe = m.range.first
                while (probe < working.length && working[probe].isWhitespace()) probe++
                if (probe >= mask.size || !mask[probe]) continue
                val replacement = transform(m) ?: continue
                sb.replace(m.range.first, m.range.last + 1, replacement)
            }
            working = sb.toString()
        }

        if (moduleResolver != null) {
            val ml = setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL)
            val mOnly = setOf(RegexOption.MULTILINE)

            applySafe("""^[ \t]*import[ \t]+\{([^}]*)\}[ \t]+from[ \t]+['"]([^'"]+)['"][ \t]*;?""", ml) { m ->
                val modId = moduleResolver(m.groupValues[2]) ?: return@applySafe null
                val props = parseNamedSpecifiers(m.groupValues[1])
                    .joinToString(", ") { (local, exp) -> if (local == exp) local else "$local: $exp" }
                if (props.isEmpty()) "__requireLocal(\"$modId\");" else "const { $props } = __requireLocal(\"$modId\");"
            }
            applySafe("""^[ \t]*import[ \t]+\*[ \t]+as[ \t]+([A-Za-z0-9_$]+)[ \t]+from[ \t]+['"]([^'"]+)['"][ \t]*;?""", mOnly) { m ->
                val modId = moduleResolver(m.groupValues[2]) ?: return@applySafe null
                "const ${m.groupValues[1]} = __requireLocal(\"$modId\");"
            }
            applySafe("""^[ \t]*import[ \t]+([A-Za-z0-9_$]+)[ \t]+from[ \t]+['"]([^'"]+)['"][ \t]*;?""", mOnly) { m ->
                val modId = moduleResolver(m.groupValues[2]) ?: return@applySafe null
                val name = m.groupValues[1]
                "const $name = __requireLocal(\"$modId\").default ?? __requireLocal(\"$modId\");"
            }
            applySafe("""^[ \t]*import[ \t]+['"]([^'"]+)['"][ \t]*;?""", mOnly) { m ->
                val modId = moduleResolver(m.groupValues[1]) ?: return@applySafe null
                "__requireLocal(\"$modId\");"
            }
            applySafe("""^[ \t]*export[ \t]+\{([^}]*)\}[ \t]+from[ \t]+['"]([^'"]+)['"][ \t]*;?""", ml) { m ->
                val modId = moduleResolver(m.groupValues[2]) ?: return@applySafe null
                parseNamedSpecifiers(m.groupValues[1]).joinToString(" ") { (local, exp) ->
                    exports.add(exp)
                    "$targetObj[\"$exp\"] = __requireLocal(\"$modId\")[\"$local\"];"
                }
            }
            applySafe("""^[ \t]*export[ \t]+\*[ \t]+from[ \t]+['"]([^'"]+)['"][ \t]*;?""", mOnly) { m ->
                val modId = moduleResolver(m.groupValues[1]) ?: return@applySafe null
                "Object.assign($targetObj, __requireLocal(\"$modId\"));"
            }
        }

        val mOnly = setOf(RegexOption.MULTILINE)
        val ml = setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL)

        applySafe("""^[ \t]*export[ \t]+(async[ \t]+)?function(\*[ \t]*|[ \t]+)([A-Za-z0-9_$]+)""", mOnly) { m ->
            val asyncKw = if (m.groupValues[1].isEmpty()) "" else "async "
            val star = if (m.groupValues[2].contains('*')) "* " else " "
            val name = m.groupValues[3]
            localBindings.add(name)
            "${asyncKw}function$star$name"
        }
        applySafe("""^[ \t]*export[ \t]+class[ \t]+([A-Za-z0-9_$]+)""", mOnly) { m ->
            val name = m.groupValues[1]
            localBindings.add(name)
            "class $name"
        }
        applySafe("""^[ \t]*export[ \t]+(const|let|var)[ \t]+([A-Za-z0-9_$]+)""", mOnly) { m ->
            val name = m.groupValues[2]
            localBindings.add(name)
            "${m.groupValues[1]} $name"
        }
        applySafe("""^[ \t]*export[ \t]+(const|let|var)[ \t]+\{([^}]+)\}""", mOnly) { m ->
            for ((_, exp) in parseNamedSpecifiers(m.groupValues[2])) localBindings.add(exp)
            "${m.groupValues[1]} {${m.groupValues[2]}}"
        }
        applySafe("""^[ \t]*export[ \t]+default[ \t]+(?:(async[ \t]+)?function(\*[ \t]*|[ \t]*)([A-Za-z0-9_$]*))""", mOnly) { m ->
            val asyncKw = if (m.groupValues[1].isEmpty()) "" else "async "
            val star = if (m.groupValues[2].contains('*')) "* " else " "
            val name = m.groupValues[3]
            exports.add("default")
            if (name.isNotEmpty()) {
                aliasAssignments.add("$targetObj[\"default\"] = $name;")
                "${asyncKw}function$star$name"
            } else {
                "$targetObj[\"default\"] = ${asyncKw}function$star"
            }
        }
        applySafe("""^[ \t]*export[ \t]+default[ \t]+""", mOnly) {
            exports.add("default")
            "$targetObj[\"default\"] = "
        }
        applySafe("""^[ \t]*export[ \t]*\{([^}]*)\}[ \t]*;?""", ml) { m ->
            for ((local, exp) in parseNamedSpecifiers(m.groupValues[1])) {
                exports.add(exp)
                aliasAssignments.add("$targetObj[\"$exp\"] = $local;")
            }
            ""
        }

        return ESMRewriteResult(working, exports + localBindings, localBindings, aliasAssignments)
    }

    private fun parseNamedSpecifiers(body: String): List<Pair<String, String>> {
        val cleaned = body
            .replace(Regex("""//[^\n]*"""), "")
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        val out = mutableListOf<Pair<String, String>>()
        for (rawItem in cleaned.split(',')) {
            val item = rawItem.trim()
            if (item.isEmpty() || item.startsWith("type ")) continue
            val asMatch = Regex("""\s+as\s+""").find(item)
            if (asMatch != null) {
                val local = item.substring(0, asMatch.range.first).trim()
                val exp = item.substring(asMatch.range.last + 1).trim()
                if (local.isNotEmpty() && exp.isNotEmpty()) out.add(local to exp)
            } else if (item.contains(':')) {
                val parts = item.split(':', limit = 2)
                val v = parts[1].trim()
                if (v.isNotEmpty()) out.add(v to v)
            } else {
                out.add(item to item)
            }
        }
        return out
    }
}
