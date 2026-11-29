package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalNovaColors
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
  data class Paragraph(val text: String) : MarkdownBlock
  data class Heading(val level: Int, val text: String) : MarkdownBlock
  data class Bullet(val text: String) : MarkdownBlock
  data class Numbered(val number: String, val text: String) : MarkdownBlock
  data class Quote(val text: String) : MarkdownBlock
  data class CodeBlock(val language: String, val code: String) : MarkdownBlock
}

@Composable
fun MarkdownText(
  markdown: String,
  modifier: Modifier = Modifier,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
  val novaColors = LocalNovaColors.current

  SelectionContainer {
    Column(
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      blocks.forEach { block ->
        when (block) {
          is MarkdownBlock.Heading -> {
            val style = when (block.level) {
              1 -> MaterialTheme.typography.headlineSmall
              2 -> MaterialTheme.typography.titleMedium
              else -> MaterialTheme.typography.titleSmall
            }
            Text(
              text = parseInlineStyles(block.text, novaColors.codeBackground, MaterialTheme.colorScheme.primary),
              style = style,
              color = textColor,
            )
          }
          is MarkdownBlock.Paragraph -> {
            Text(
              text = parseInlineStyles(block.text, novaColors.codeBackground, MaterialTheme.colorScheme.primary),
              style = MaterialTheme.typography.bodyLarge,
              color = textColor,
            )
          }
          is MarkdownBlock.Bullet -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "•",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = parseInlineStyles(block.text, novaColors.codeBackground, MaterialTheme.colorScheme.primary),
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
              )
            }
          }
          is MarkdownBlock.Numbered -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "${block.number}.",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = parseInlineStyles(block.text, novaColors.codeBackground, MaterialTheme.colorScheme.primary),
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
              )
            }
          }
          is MarkdownBlock.Quote -> {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(novaColors.surfaceElevated)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = parseInlineStyles(block.text, novaColors.codeBackground, MaterialTheme.colorScheme.primary),
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          is MarkdownBlock.CodeBlock -> {
            SyntaxHighlightedCodeBlock(
              language = block.language,
              code = block.code,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SyntaxHighlightedCodeBlock(
  language: String,
  code: String,
) {
  val novaColors = LocalNovaColors.current
  val clipboard = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500L)
      copied = false
    }
  }

  val highlighted = remember(code, novaColors) {
    highlightSyntax(
      code = code,
      defaultColor = Color(0xFFE6EDF3),
      keywordColor = Color(0xFF79C0FF),
      stringColor = Color(0xFFA5D6FF),
      commentColor = Color(0xFF8B949E),
      numberColor = Color(0xFF5BB5A2),
    )
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF0D0E10))
      .border(1.dp, novaColors.border, RoundedCornerShape(10.dp)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xFF16181C))
        .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = language.ifBlank { "code" }.lowercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = Color(0xFF9AA0A6),
      )
      IconButton(
        onClick = {
          clipboard.setText(AnnotatedString(code))
          copied = true
        },
        modifier = Modifier.size(32.dp),
      ) {
        Icon(
          imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
          contentDescription = "Copy code",
          tint = if (copied) Color(0xFF5BB5A2) else Color(0xFF9AA0A6),
          modifier = Modifier.size(16.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = highlighted,
      style = MaterialTheme.typography.bodySmall.copy(
        fontFamily = MonoFontFamily,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 10.dp),
    )
  }
}

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
  val lines = input.lines()
  val result = mutableListOf<MarkdownBlock>()
  var i = 0
  val paragraphBuffer = mutableListOf<String>()

  fun flushParagraph() {
    if (paragraphBuffer.isNotEmpty()) {
      result.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
      paragraphBuffer.clear()
    }
  }

  while (i < lines.size) {
    val line = lines[i]
    val trimmed = line.trim()

    if (trimmed.startsWith("```")) {
      flushParagraph()
      val lang = trimmed.removePrefix("```").trim()
      val codeLines = mutableListOf<String>()
      i++
      while (i < lines.size && !lines[i].trim().startsWith("```")) {
        codeLines.add(lines[i])
        i++
      }
      result.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
      i++
      continue
    }

    if (trimmed.isEmpty()) {
      flushParagraph()
      i++
      continue
    }

    when {
      trimmed.startsWith("### ") -> {
        flushParagraph()
        result.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
      }
      trimmed.startsWith("## ") -> {
        flushParagraph()
        result.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
      }
      trimmed.startsWith("# ") -> {
        flushParagraph()
        result.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
      }
      trimmed.startsWith("> ") -> {
        flushParagraph()
        result.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
      }
      trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
        flushParagraph()
        result.add(MarkdownBlock.Bullet(trimmed.drop(2).trim()))
      }
      Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
        flushParagraph()
        val dotIdx = trimmed.indexOf('.')
        val num = trimmed.substring(0, dotIdx)
        val content = trimmed.substring(dotIdx + 1).trim()
        result.add(MarkdownBlock.Numbered(num, content))
      }
      else -> paragraphBuffer.add(line)
    }
    i++
  }

  flushParagraph()
  return result
}

private fun parseInlineStyles(
  text: String,
  inlineCodeBg: Color,
  accentColor: Color,
): AnnotatedString = buildAnnotatedString {
  var index = 0
  while (index < text.length) {
    when {
      text.startsWith("**", index) -> {
        val end = text.indexOf("**", index + 2)
        if (end != -1) {
          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
            append(text.substring(index + 2, end))
          }
          index = end + 2
        } else {
          append(text[index])
          index++
        }
      }
      text[index] == '`' -> {
        val end = text.indexOf('`', index + 1)
        if (end != -1) {
          withStyle(
            SpanStyle(
              fontFamily = MonoFontFamily,
              background = inlineCodeBg,
              color = accentColor,
              fontSize = 13.sp,
            )
          ) {
            append(" ${text.substring(index + 1, end)} ")
          }
          index = end + 1
        } else {
          append(text[index])
          index++
        }
      }
      text[index] == '*' -> {
        val end = text.indexOf('*', index + 1)
        if (end != -1 && end > index + 1) {
          withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            append(text.substring(index + 1, end))
          }
          index = end + 1
        } else {
          append(text[index])
          index++
        }
      }
      else -> {
        append(text[index])
        index++
      }
    }
  }
}

private fun highlightSyntax(
  code: String,
  defaultColor: Color,
  keywordColor: Color,
  stringColor: Color,
  commentColor: Color,
  numberColor: Color,
): AnnotatedString = buildAnnotatedString {
  val keywords = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when",
    "for", "while", "suspend", "import", "package", "private", "public", "override", "data",
    "sealed", "def", "async", "await", "const", "let", "function", "export", "from", "try",
    "catch", "throw", "true", "false", "null", "None", "SELECT", "FROM", "WHERE", "INSERT",
  )
  val lines = code.lines()
  lines.forEachIndexed { lineIdx, line ->
    val trimmed = line.trimStart()
    if (trimmed.startsWith("//") || trimmed.startsWith("#")) {
      withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
        append(line)
      }
    } else {
      val tokenRegex = Regex("\"[^\"]*\"|'[^']*'|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_][A-Za-z0-9_]*\\b")
      var cursor = 0
      for (match in tokenRegex.findAll(line)) {
        if (match.range.first > cursor) {
          withStyle(SpanStyle(color = defaultColor)) {
            append(line.substring(cursor, match.range.first))
          }
        }
        val token = match.value
        val color = when {
          token.startsWith("\"") || token.startsWith("'") -> stringColor
          token.first().isDigit() -> numberColor
          token in keywords -> keywordColor
          else -> defaultColor
        }
        withStyle(SpanStyle(color = color)) {
          append(token)
        }
        cursor = match.range.last + 1
      }
      if (cursor < line.length) {
        withStyle(SpanStyle(color = defaultColor)) {
          append(line.substring(cursor))
        }
      }
    }
    if (lineIdx < lines.lastIndex) append("\n")
  }
}
