package br.com.terras.app.dsm.ui.component

/**
 * Lightweight, dependency-free LaTeX math to readable code-style expression formatter.
 *
 * Converts AI-emitted LaTeX display (`$$...$$`, `\[...\]`) and inline (`$...$`, `\(...\)`)
 * formulas into clean Unicode/ASCII expressions while preserving `**bold**` markers for
 * `\mathbf{...}` / `\textbf{...}` and keeping currency amounts (`$1,000.00`) untouched.
 */
object AiMathMarkdownFormatter {

    private val symbolMap = mapOf(
        "times" to " × ",
        "cdot" to " · ",
        "div" to " ÷ ",
        "pm" to " ± ",
        "mp" to " ∓ ",
        "approx" to " ≈ ",
        "simeq" to " ≈ ",
        "cong" to " ≅ ",
        "equiv" to " ≡ ",
        "neq" to " ≠ ",
        "ne" to " ≠ ",
        "leq" to " ≤ ",
        "le" to " ≤ ",
        "geq" to " ≥ ",
        "ge" to " ≥ ",
        "ll" to " ≪ ",
        "gg" to " ≫ ",
        "to" to " → ",
        "rightarrow" to " → ",
        "leftarrow" to " ← ",
        "leftrightarrow" to " ↔ ",
        "implies" to " ⇒ ",
        "iff" to " ⇔ ",
        "infty" to "∞",
        "sum" to "∑",
        "prod" to "∏",
        "int" to "∫",
        "partial" to "∂",
        "percent" to "%",
        "alpha" to "α",
        "beta" to "β",
        "gamma" to "γ",
        "delta" to "δ",
        "epsilon" to "ε",
        "varepsilon" to "ε",
        "zeta" to "ζ",
        "eta" to "η",
        "theta" to "θ",
        "lambda" to "λ",
        "mu" to "μ",
        "nu" to "ν",
        "xi" to "ξ",
        "pi" to "π",
        "rho" to "ρ",
        "sigma" to "σ",
        "tau" to "τ",
        "phi" to "φ",
        "varphi" to "φ",
        "chi" to "χ",
        "psi" to "ψ",
        "omega" to "ω",
        "Delta" to "Δ",
        "Sigma" to "Σ",
        "Pi" to "Π",
        "Omega" to "Ω",
        "Theta" to "Θ",
        "Lambda" to "Λ",
        "Gamma" to "Γ",
        "Phi" to "Φ",
        "Psi" to "Ψ"
    )

    private val superscriptMap = mapOf(
        '0' to '⁰',
        '1' to '¹',
        '2' to '²',
        '3' to '³',
        '4' to '⁴',
        '5' to '⁵',
        '6' to '⁶',
        '7' to '⁷',
        '8' to '⁸',
        '9' to '⁹',
        '+' to '⁺',
        '-' to '⁻',
        '=' to '⁼',
        '(' to '⁽',
        ')' to '⁾',
        'n' to 'ⁿ',
        'i' to 'ⁱ'
    )

    private val binaryOpsRequiringParens = setOf('+', '-', '*', '×', '÷', '/')

    /**
     * Converts a raw LaTeX math expression (without outer `$$`/`$`/`\[`/`\]` delimiters)
     * into readable math text, retaining `**...**` for `\mathbf`/`\textbf` emphasis.
     */
    fun formatLatexToReadableMath(rawLatex: String): String {
        if (rawLatex.isBlank()) return ""
        val converted = convertLatexSegment(rawLatex.replace("\r\n", "\n"))
        return converted
            .lines()
            .joinToString("\n") { line ->
                line.replace(Regex("""[ \t]{2,}"""), " ").trim()
            }
            .trim()
    }

    /**
     * If `raw[startIndex]` is `$` and opens a valid inline LaTeX expression (not a currency literal
     * such as `$10,000.00 / $45,300.00`), returns the inclusive index of the closing `$`.
     * Escaped `\$` tokens inside the expression are skipped without terminating the span.
     */
    fun findInlineLatexEnd(raw: String, startIndex: Int): Int? {
        if (startIndex < 0 || startIndex >= raw.length || raw[startIndex] != '$') return null
        if (startIndex > 0 && raw[startIndex - 1] == '\\') return null
        if (startIndex + 1 >= raw.length || raw[startIndex + 1] == '$') return null
        if (raw[startIndex + 1].isWhitespace()) return null

        var j = startIndex + 1
        while (j < raw.length) {
            val c = raw[j]
            if (c == '\\' && j + 1 < raw.length) {
                j += 2
                continue
            }
            if (c == '\n') {
                return null
            }
            if (c == '$') {
                if (j + 1 < raw.length && raw[j + 1] == '$') {
                    return null
                }
                if (raw[j - 1].isWhitespace()) {
                    return null
                }
                val inner = raw.substring(startIndex + 1, j)
                return if (isLikelyLatexMath(inner)) j else null
            }
            j++
        }
        return null
    }

    /**
     * If `raw` starts with `\(` at [startIndex], returns the start index of the matching `\)`.
     */
    fun findParenInlineLatexEnd(raw: String, startIndex: Int): Int? {
        if (!raw.startsWith("\\(", startIndex)) return null
        var j = startIndex + 2
        while (j < raw.length - 1) {
            if (raw[j] == '\\' && raw[j + 1] == ')') {
                return j
            }
            if (raw[j] == '\\' && j + 1 < raw.length) {
                j += 2
                continue
            }
            j++
        }
        return null
    }

    /**
     * Heuristic distinguishing genuine inline LaTeX expressions from ordinary currency spans.
     */
    fun isLikelyLatexMath(inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains('\\') ||
            trimmed.contains('^') ||
            trimmed.contains('{') ||
            trimmed.contains('}')
        ) {
            return true
        }
        // Subscript or algebraic equality/comparison with variable letters (e.g., "x = 2", "RSI_14 < 30")
        val hasLetter = trimmed.any { it.isLetter() }
        if (trimmed.contains('_') && hasLetter) return true
        val hasMathRelation = trimmed.any { it == '=' || it == '<' || it == '>' || it == '≈' || it == '≤' || it == '≥' }
        return hasLetter && hasMathRelation
    }

    private fun convertLatexSegment(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        val n = input.length

        while (i < n) {
            when (val ch = input[i]) {
                '\\' -> {
                    if (i + 1 >= n) {
                        i++
                        continue
                    }
                    val next = input[i + 1]
                    when (next) {
                        '\\' -> {
                            sb.append('\n')
                            i += 2
                        }
                        '$', '%', '&', '#', '_', '{', '}' -> {
                            sb.append(next)
                            i += 2
                        }
                        '|' -> {
                            sb.append('|')
                            i += 2
                        }
                        ',', ';', ':', ' ' -> {
                            sb.append(' ')
                            i += 2
                        }
                        '!' -> {
                            i += 2
                        }
                        else -> {
                            if (next.isLetter()) {
                                var cmdEnd = i + 1
                                while (cmdEnd < n && input[cmdEnd].isLetter()) {
                                    cmdEnd++
                                }
                                val cmd = input.substring(i + 1, cmdEnd)
                                i = handleCommand(input, cmd, cmdEnd, sb)
                            } else {
                                sb.append(next)
                                i += 2
                            }
                        }
                    }
                }
                '^' -> {
                    i = handleScript(input, i + 1, isSuperscript = true, sb = sb)
                }
                '_' -> {
                    i = handleScript(input, i + 1, isSuperscript = false, sb = sb)
                }
                '{' -> {
                    val group = readBraceGroup(input, i)
                    if (group != null) {
                        sb.append(convertLatexSegment(group.first))
                        i = group.second
                    } else {
                        i++
                    }
                }
                '}' -> {
                    i++
                }
                '&' -> {
                    sb.append(' ')
                    i++
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun handleCommand(
        input: String,
        cmd: String,
        afterCmdIndex: Int,
        sb: StringBuilder
    ): Int {
        var idx = afterCmdIndex
        when (cmd) {
            "frac", "dfrac", "tfrac" -> {
                idx = skipSpaces(input, idx)
                val numGroup = readBraceGroup(input, idx)
                if (numGroup != null) {
                    val denStart = skipSpaces(input, numGroup.second)
                    val denGroup = readBraceGroup(input, denStart)
                    if (denGroup != null) {
                        val numText = convertLatexSegment(numGroup.first).trim()
                        val denText = convertLatexSegment(denGroup.first).trim()
                        val formattedNum = if (needsFractionParens(numText)) "($numText)" else numText
                        val formattedDen = if (needsFractionParens(denText)) "($denText)" else denText
                        sb.append(formattedNum).append(" / ").append(formattedDen)
                        return denGroup.second
                    }
                }
                sb.append('/')
                return afterCmdIndex
            }
            "sqrt" -> {
                idx = skipSpaces(input, idx)
                var rootPrefix = ""
                if (idx < input.length && input[idx] == '[') {
                    val closeBracket = input.indexOf(']', idx + 1)
                    if (closeBracket > idx) {
                        val rootDegree = convertLatexSegment(input.substring(idx + 1, closeBracket)).trim()
                        if (rootDegree.isNotEmpty()) {
                            rootPrefix = rootDegree
                        }
                        idx = skipSpaces(input, closeBracket + 1)
                    }
                }
                val exprGroup = readBraceGroup(input, idx)
                return if (exprGroup != null) {
                    val inner = convertLatexSegment(exprGroup.first).trim()
                    sb.append(rootPrefix).append("√(").append(inner).append(')')
                    exprGroup.second
                } else {
                    sb.append(rootPrefix).append('√')
                    afterCmdIndex
                }
            }
            "mathbf", "textbf", "boldsymbol", "bm" -> {
                idx = skipSpaces(input, idx)
                val group = readBraceGroup(input, idx)
                return if (group != null) {
                    val converted = convertLatexSegment(group.first)
                    val trimmed = converted.trim()
                    if (trimmed.isNotEmpty()) {
                        sb.append("**").append(trimmed).append("**")
                    }
                    group.second
                } else {
                    afterCmdIndex
                }
            }
            "text", "mathrm", "textrm", "operatorname", "mathit", "mathsf", "mbox" -> {
                idx = skipSpaces(input, idx)
                val group = readBraceGroup(input, idx)
                return if (group != null) {
                    sb.append(convertLatexSegment(group.first))
                    group.second
                } else {
                    afterCmdIndex
                }
            }
            "left", "right", "big", "Big", "bigg", "Bigg" -> {
                // Keep delimiter immediately following \left or \right without emitting macro text
                return idx
            }
            "begin", "end" -> {
                idx = skipSpaces(input, idx)
                val group = readBraceGroup(input, idx)
                if (cmd == "end" && sb.isNotEmpty() && !sb.endsWith("\n")) {
                    sb.append('\n')
                }
                return group?.second ?: afterCmdIndex
            }
            "quad", "qquad" -> {
                sb.append(' ')
                return idx
            }
            else -> {
                val mapped = symbolMap[cmd]
                if (mapped != null) {
                    sb.append(mapped)
                    // Consume single trailing space after symbol macro if mapped already ends with space
                    return if (mapped.endsWith(' ') && idx < input.length && input[idx] == ' ') {
                        idx + 1
                    } else {
                        idx
                    }
                }
                val braced = readBraceGroup(input, skipSpaces(input, idx))
                return if (braced != null && idx < input.length && input[skipSpaces(input, idx)] == '{') {
                    sb.append(cmd).append('(').append(convertLatexSegment(braced.first).trim()).append(')')
                    braced.second
                } else {
                    sb.append(cmd)
                    idx
                }
            }
        }
    }

    private fun handleScript(
        input: String,
        startIdx: Int,
        isSuperscript: Boolean,
        sb: StringBuilder
    ): Int {
        var idx = skipSpaces(input, startIdx)
        if (idx >= input.length) return idx

        val (rawContent, nextIdx) = if (input[idx] == '{') {
            val group = readBraceGroup(input, idx) ?: return idx + 1
            group.first to group.second
        } else {
            input[idx].toString() to (idx + 1)
        }

        val converted = convertLatexSegment(rawContent).trim()
        if (converted.isEmpty()) return nextIdx

        if (isSuperscript) {
            val unicodeSup = buildString {
                for (c in converted) {
                    val mapped = superscriptMap[c]
                    if (mapped != null) append(mapped) else return@buildString
                }
            }
            if (unicodeSup.length == converted.length) {
                sb.append(unicodeSup)
            } else if (converted.length == 1) {
                sb.append('^').append(converted)
            } else {
                sb.append("^(").append(converted).append(')')
            }
        } else {
            if (converted.any { it.isWhitespace() }) {
                sb.append("_(").append(converted).append(')')
            } else {
                sb.append('_').append(converted)
            }
        }
        return nextIdx
    }

    private fun readBraceGroup(input: String, openBraceIdx: Int): Pair<String, Int>? {
        if (openBraceIdx >= input.length || input[openBraceIdx] != '{') return null
        var depth = 0
        var i = openBraceIdx
        while (i < input.length) {
            val c = input[i]
            if (c == '\\' && i + 1 < input.length) {
                i += 2
                continue
            }
            if (c == '{') {
                depth++
            } else if (c == '}') {
                depth--
                if (depth == 0) {
                    return input.substring(openBraceIdx + 1, i) to (i + 1)
                }
            }
            i++
        }
        // Unclosed brace group (e.g., during streaming): consume until end safely
        return input.substring(openBraceIdx + 1) to input.length
    }

    private fun skipSpaces(input: String, startIdx: Int): Int {
        var i = startIdx
        while (i < input.length && (input[i] == ' ' || input[i] == '\t')) {
            i++
        }
        return i
    }

    private fun needsFractionParens(text: String): Boolean {
        val core = text.removePrefix("**").removeSuffix("**").trim()
        if (core.isEmpty()) return false
        if ((core.startsWith("(") && core.endsWith(")")) ||
            (core.startsWith("|") && core.endsWith("|"))
        ) {
            // Check whether outer delimiters enclose the entire expression
            if (core.startsWith("(")) {
                var depth = 0
                var closedEarly = false
                for (idx in core.indices) {
                    when (core[idx]) {
                        '(' -> depth++
                        ')' -> {
                            depth--
                            if (depth == 0 && idx < core.lastIndex) {
                                closedEarly = true
                                break
                            }
                        }
                    }
                }
                if (!closedEarly) return false
            } else {
                // Outer |...| with no intermediate |
                val middle = core.substring(1, core.lastIndex)
                if (!middle.contains('|')) return false
            }
        }

        var parenDepth = 0
        var inAbs = false
        for (idx in core.indices) {
            val c = core[idx]
            when (c) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '|' -> inAbs = !inAbs
                else -> {
                    if (parenDepth == 0 && !inAbs && c in binaryOpsRequiringParens) {
                        // Leading unary minus (e.g. "-$100") doesn't need parens
                        if (c == '-' && idx == 0) continue
                        return true
                    }
                }
            }
        }
        return false
    }
}
