package com.deck.terminal.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.util.Locale

private const val MAX_HIGHLIGHT_CHARS = 60_000

internal enum class CodeLanguage(val badge: String) {
    KOTLIN("KOTLIN"),
    JAVA("JAVA"),
    PYTHON("PYTHON"),
    SHELL("SHELL"),
    JSON("JSON"),
    YAML("YAML"),
    JS("JS"),
    XML("XML"),
    PLAIN("TEXT")
}

internal fun detectCodeLanguage(fileName: String): CodeLanguage {
    val lower = fileName.lowercase(Locale.US)
    if (lower == "dockerfile" || lower == "makefile" || lower.endsWith("rc") || lower == ".profile") {
        return CodeLanguage.SHELL
    }
    return when (lower.substringAfterLast('.', "")) {
        "kt", "kts" -> CodeLanguage.KOTLIN
        "java", "gradle" -> CodeLanguage.JAVA
        "py" -> CodeLanguage.PYTHON
        "sh", "bash", "zsh", "conf", "ini", "env" -> CodeLanguage.SHELL
        "json" -> CodeLanguage.JSON
        "yml", "yaml", "toml" -> CodeLanguage.YAML
        "js", "jsx", "ts", "tsx", "mjs", "cjs" -> CodeLanguage.JS
        "xml", "html", "htm", "svg" -> CodeLanguage.XML
        else -> CodeLanguage.PLAIN
    }
}

internal class CodeSyntaxVisualTransformation(
    private val language: CodeLanguage,
    private val searchQuery: String = ""
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = highlightCode(text.text, language, searchQuery)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

private object SyntaxPalette {
    val Keyword = SpanStyle(color = Color(0xFFC792EA))
    val StringLiteral = SpanStyle(color = Color(0xFFE5C07B))
    val Comment = SpanStyle(color = Color(0xFF6B7280))
    val Number = SpanStyle(color = Color(0xFF7DD3FC))
    val TypeOrKey = SpanStyle(color = Color(0xFF93C5FD))
    val AnnotationOrVar = SpanStyle(color = Color(0xFFFCA5A5))
    val SearchMatch = SpanStyle(background = Color(0x66FACC15), color = Color(0xFFFFFFFF))
}

private val C_LIKE_REGEX = Regex(
    "/\\*[\\s\\S]*?\\*/|//[^\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`|@[A-Za-z_][A-Za-z0-9_]*|\\b0x[0-9a-fA-F_]+\\b|\\b\\d+(?:\\.\\d+)?[fFlL]?\\b|\\b[A-Za-z_][A-Za-z0-9_]*\\b"
)

private val HASH_LANG_REGEX = Regex(
    "#[^\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\\$\\{?[A-Za-z_][A-Za-z0-9_]*\\}?|@[A-Za-z_][A-Za-z0-9_]*|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_][A-Za-z0-9_-]*\\b"
)

private val JSON_REGEX = Regex(
    "\"(?:\\\\.|[^\"\\\\])*\"|-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b|\\b(?:true|false|null)\\b"
)

private val XML_REGEX = Regex(
    "<!--[\\s\\S]*?-->|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|</?[A-Za-z][A-Za-z0-9:._-]*|/?>|\\b[A-Za-z_:][A-Za-z0-9:._-]*(?=\\s*=)"
)

private val KOTLIN_KEYWORDS = setOf(
    "package", "import", "class", "interface", "object", "fun", "val", "var",
    "if", "else", "when", "for", "while", "do", "return", "break", "continue",
    "try", "catch", "finally", "throw", "in", "is", "as", "by", "private",
    "public", "internal", "protected", "override", "open", "data", "sealed",
    "enum", "companion", "suspend", "true", "false", "null", "this", "super"
)

private val JAVA_KEYWORDS = setOf(
    "package", "import", "class", "interface", "enum", "extends", "implements",
    "public", "private", "protected", "static", "final", "void", "new",
    "if", "else", "switch", "case", "default", "for", "while", "do", "return",
    "try", "catch", "finally", "throw", "throws", "true", "false", "null",
    "this", "super", "int", "long", "boolean", "double", "float", "byte"
)

private val JS_KEYWORDS = setOf(
    "const", "let", "var", "function", "return", "if", "else", "switch", "case",
    "for", "while", "do", "break", "continue", "class", "extends", "new",
    "import", "export", "from", "default", "async", "await", "try", "catch",
    "finally", "throw", "typeof", "true", "false", "null", "undefined", "this"
)

private val PYTHON_KEYWORDS = setOf(
    "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while",
    "in", "not", "and", "or", "is", "return", "yield", "break", "continue",
    "pass", "try", "except", "finally", "raise", "with", "lambda", "async",
    "await", "True", "False", "None", "self"
)

private val SHELL_KEYWORDS = setOf(
    "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while",
    "case", "esac", "function", "return", "exit", "export", "local", "echo",
    "cd", "ls", "cat", "grep", "awk", "sed", "git", "apt", "chmod", "mkdir",
    "rm", "cp", "mv", "true", "false"
)

private fun highlightCode(
    raw: String,
    language: CodeLanguage,
    searchQuery: String
): AnnotatedString {
    if (raw.isEmpty() || raw.length > MAX_HIGHLIGHT_CHARS) {
        return AnnotatedString(raw)
    }
    val highlightSyntax = language != CodeLanguage.PLAIN
    val highlightSearch = searchQuery.isNotBlank()
    if (!highlightSyntax && !highlightSearch) {
        return AnnotatedString(raw)
    }

    return buildAnnotatedString {
        append(raw)
        if (highlightSyntax) {
            applySyntaxStyles(raw, language)
        }
        if (highlightSearch) {
            var idx = raw.indexOf(searchQuery, startIndex = 0, ignoreCase = true)
            while (idx >= 0) {
                addStyle(SyntaxPalette.SearchMatch, idx, idx + searchQuery.length)
                idx = raw.indexOf(searchQuery, startIndex = idx + searchQuery.length, ignoreCase = true)
            }
        }
    }
}

private fun AnnotatedString.Builder.applySyntaxStyles(raw: String, language: CodeLanguage) {
    when (language) {
        CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.JS -> {
            val keywords = when (language) {
                CodeLanguage.KOTLIN -> KOTLIN_KEYWORDS
                CodeLanguage.JAVA -> JAVA_KEYWORDS
                else -> JS_KEYWORDS
            }
            for (match in C_LIKE_REGEX.findAll(raw)) {
                val token = match.value
                val style = when {
                    token.startsWith("//") || token.startsWith("/*") -> SyntaxPalette.Comment
                    token.startsWith("\"") || token.startsWith("'") || token.startsWith("`") -> SyntaxPalette.StringLiteral
                    token.startsWith("@") -> SyntaxPalette.AnnotationOrVar
                    token[0].isDigit() -> SyntaxPalette.Number
                    token in keywords -> SyntaxPalette.Keyword
                    token[0].isUpperCase() && token.length > 1 -> SyntaxPalette.TypeOrKey
                    else -> null
                }
                if (style != null) addStyle(style, match.range.first, match.range.last + 1)
            }
        }

        CodeLanguage.PYTHON, CodeLanguage.SHELL, CodeLanguage.YAML -> {
            val keywords = when (language) {
                CodeLanguage.PYTHON -> PYTHON_KEYWORDS
                CodeLanguage.SHELL -> SHELL_KEYWORDS
                else -> setOf("true", "false", "null", "yes", "no")
            }
            for (match in HASH_LANG_REGEX.findAll(raw)) {
                val token = match.value
                val style = when {
                    token.startsWith("#") -> SyntaxPalette.Comment
                    token.startsWith("\"") || token.startsWith("'") -> SyntaxPalette.StringLiteral
                    token.startsWith("$") || token.startsWith("@") -> SyntaxPalette.AnnotationOrVar
                    token[0].isDigit() -> SyntaxPalette.Number
                    language == CodeLanguage.YAML && isFollowedByColon(raw, match.range.last + 1) -> SyntaxPalette.TypeOrKey
                    token in keywords -> SyntaxPalette.Keyword
                    else -> null
                }
                if (style != null) addStyle(style, match.range.first, match.range.last + 1)
            }
        }

        CodeLanguage.JSON -> {
            for (match in JSON_REGEX.findAll(raw)) {
                val token = match.value
                val style = when {
                    token.startsWith("\"") -> {
                        if (isFollowedByColon(raw, match.range.last + 1)) {
                            SyntaxPalette.TypeOrKey
                        } else {
                            SyntaxPalette.StringLiteral
                        }
                    }
                    token == "true" || token == "false" || token == "null" -> SyntaxPalette.Keyword
                    else -> SyntaxPalette.Number
                }
                addStyle(style, match.range.first, match.range.last + 1)
            }
        }

        CodeLanguage.XML -> {
            for (match in XML_REGEX.findAll(raw)) {
                val token = match.value
                val style = when {
                    token.startsWith("<!--") -> SyntaxPalette.Comment
                    token.startsWith("\"") || token.startsWith("'") -> SyntaxPalette.StringLiteral
                    token.startsWith("<") || token.endsWith(">") -> SyntaxPalette.Keyword
                    else -> SyntaxPalette.TypeOrKey
                }
                addStyle(style, match.range.first, match.range.last + 1)
            }
        }

        CodeLanguage.PLAIN -> Unit
    }
}

private fun isFollowedByColon(text: String, startIndex: Int): Boolean {
    var i = startIndex
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) {
        i++
    }
    return i < text.length && text[i] == ':'
}
