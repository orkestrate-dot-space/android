package space.orkestrate.android.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Two-tone heading: `Lead fact.` in white + `The elaboration.` in white/45%.
 * Must use a display/title scale >= 24sp so white/45% meets contrast rules.
 */
@Composable
fun OrkTwoToneHeading(
  lead: String,
  rest: String,
  modifier: Modifier = Modifier,
  style: TextStyle = Ork.Display,
  inline: Boolean = false,
) {
  val text = buildAnnotatedString {
    withStyle(SpanStyle(color = Ork.Ink)) { append(lead) }
    if (rest.isNotBlank()) {
      append(if (inline) " " else "\n")
      withStyle(SpanStyle(color = Ork.InkMuted)) { append(rest) }
    }
  }
  Text(text = text, style = style, modifier = modifier)
}

/** Flat 1dp hairline divider (`white/8%` by default). */
@Composable
fun OrkHairline(
  modifier: Modifier = Modifier,
  color: Color = Ork.Rule,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(1.dp)
      .background(color),
  )
}

/** Sentence-case section heading with optional mono count and trailing action. */
@Composable
fun OrkSectionLabel(
  title: String,
  modifier: Modifier = Modifier,
  trailingCount: String? = null,
  action: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(Ork.Space.tight),
    ) {
      Text(text = title, style = Ork.Heading, color = Ork.Ink)
      if (!trailingCount.isNullOrBlank()) {
        Text(text = trailingCount, style = Ork.MonoSm, color = Ork.InkCaption)
      }
    }
    if (action != null) action()
  }
}

/**
 * Primary solid white pill (`#FFFFFF` bg, `#000000` ink).
 * Strictly one per view per orkestrate.space/design.md.
 */
@Composable
fun OrkPrimaryPill(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  compact: Boolean = false,
  trailingChevron: Boolean = false,
) {
  val minHeight = if (compact) 36.dp else 44.dp
  val hPad = if (compact) 16.dp else 20.dp
  val labelStyle = if (compact) Ork.Label else Ork.ButtonLabel
  Row(
    modifier = modifier
      .defaultMinSize(minHeight = minHeight)
      .clip(Ork.Pill)
      .alpha(if (enabled) 1f else 0.42f)
      .background(Ork.Ink)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .padding(horizontal = hPad, vertical = if (compact) 8.dp else 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Text(text = text, style = labelStyle, color = Ork.Canvas, maxLines = 1)
    if (trailingChevron) {
      Spacer(Modifier.width(6.dp))
      OrkChevronRight(color = Ork.Canvas, size = 14.dp)
    }
  }
}

/** Secondary quiet pill (`white/7%` on canvas, `white/10%` on raised sheets). */
@Composable
fun OrkQuietPill(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  compact: Boolean = false,
  onSheet: Boolean = false,
  destructive: Boolean = false,
) {
  val minHeight = if (compact) 36.dp else 44.dp
  val hPad = if (compact) 14.dp else 18.dp
  val fill = if (onSheet) Ork.FillOnSheet else Ork.FillQuiet
  val ink = if (destructive) Ork.Destructive else Ork.InkControl
  Row(
    modifier = modifier
      .defaultMinSize(minHeight = minHeight)
      .clip(Ork.Pill)
      .alpha(if (enabled) 1f else 0.42f)
      .background(fill)
      .border(1.dp, Ork.Rule, Ork.Pill)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .padding(horizontal = hPad, vertical = if (compact) 8.dp else 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Text(text = text, style = Ork.Label, color = ink, maxLines = 1)
  }
}

/** Quiet borderless text action (`48.dp` accessible tap height). */
@Composable
fun OrkTextAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  destructive: Boolean = false,
) {
  Box(
    modifier = modifier
      .defaultMinSize(minHeight = 44.dp)
      .clip(Ork.Pill)
      .alpha(if (enabled) 1f else 0.42f)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = Ork.Label,
      color = if (destructive) Ork.Destructive else Ork.InkCaption,
      maxLines = 1,
    )
  }
}

/**
 * Custom hairline-bordered quiet input field (`Ork.Tile` fill, `12.dp` radius),
 * replacing stock Material `OutlinedTextField` boxes.
 */
@Composable
fun OrkField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  isMono: Boolean = false,
  isSecret: Boolean = false,
  singleLine: Boolean = true,
  minLines: Int = 1,
  maxLines: Int = if (singleLine) 1 else 6,
  error: String? = null,
  keyboardOptions: KeyboardOptions = if (isSecret) {
    KeyboardOptions(keyboardType = KeyboardType.Password)
  } else {
    KeyboardOptions.Default
  },
  keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val focused by interactionSource.collectIsFocusedAsState()
  val borderColor = when {
    !error.isNullOrBlank() -> Ork.Destructive
    focused -> Ork.ControlEdge
    else -> Ork.Rule
  }
  val textStyle = (if (isMono) Ork.Mono else Ork.Body).copy(color = Ork.Ink)
  val placeholderStyle = (if (isMono) Ork.Mono else Ork.Body).copy(color = Ork.InkCaption)

  Column(modifier = modifier.fillMaxWidth()) {
    if (label.isNotBlank()) {
      Text(
        text = label,
        style = Ork.Caption,
        color = Ork.InkCaption,
        modifier = Modifier.padding(bottom = 6.dp),
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(Ork.Control)
        .background(Ork.Tile)
        .border(1.dp, borderColor, Ork.Control)
        .padding(horizontal = 14.dp, vertical = 13.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle,
        cursorBrush = SolidColor(Ork.Ink),
        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
          if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(text = placeholder, style = placeholderStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          inner()
        },
      )
    }
    if (!error.isNullOrBlank()) {
      OrkErrorLine(message = error, modifier = Modifier.padding(top = 6.dp))
    }
  }
}

/** Monochrome pill toggle row without Material accent tints. */
@Composable
fun OrkMonochromeSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  description: String? = null,
) {
  val thumbOffset by animateDpAsState(
    targetValue = if (checked) 18.dp else 0.dp,
    animationSpec = tween(durationMillis = 180),
    label = "OrkSwitchThumb",
  )
  Row(
    modifier = modifier
      .fillMaxWidth()
      .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
      .padding(vertical = 14.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = Ork.Space.near)) {
      Text(text = label, style = Ork.Body, color = Ork.Ink)
      if (!description.isNullOrBlank()) {
        Text(
          text = description,
          style = Ork.Caption,
          color = Ork.InkCaption,
          modifier = Modifier.padding(top = 2.dp),
        )
      }
    }
    Box(
      modifier = Modifier
        .width(44.dp)
        .height(26.dp)
        .clip(Ork.Pill)
        .background(if (checked) Ork.Ink else Ork.Tile)
        .border(1.dp, if (checked) Ork.Ink else Ork.Edge, Ork.Pill)
        .padding(3.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      Box(
        modifier = Modifier
          .offset(x = thumbOffset)
          .size(18.dp)
          .clip(CircleShape)
          .background(if (checked) Ork.Canvas else Ork.InkBody),
      )
    }
  }
}

/** Peer entry for [OrkPeerPillRow]. */
data class OrkPeerItem(
  val id: String,
  val name: String,
)

/**
 * Horizontal scrollable peer pill strip for QuickSend.
 * Selected pill uses `white/10%` fill + `white/85%` border so the Send CTA
 * remains the sole solid white pill in the sheet.
 */
@Composable
fun OrkPeerPillRow(
  peers: List<OrkPeerItem>,
  selectedPeerId: String,
  onSelect: (OrkPeerItem?) -> Unit,
  modifier: Modifier = Modifier,
  includeMeshOption: Boolean = true,
  meshLabel: String = "Mesh",
  isMono: Boolean = true,
) {
  val chipStyle = if (isMono) Ork.MonoSm else Ork.Label
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Ork.Space.tight),
    contentPadding = PaddingValues(end = Ork.Space.tight),
  ) {
    if (includeMeshOption) {
      item(key = "__mesh__") {
        PeerPillChip(
          label = meshLabel,
          selected = selectedPeerId.isBlank(),
          textStyle = chipStyle,
          onClick = { onSelect(null) },
        )
      }
    }
    items(items = peers, key = { it.id }) { peer ->
      PeerPillChip(
        label = peer.name.ifBlank { peer.id },
        selected = selectedPeerId == peer.id,
        textStyle = chipStyle,
        onClick = { onSelect(peer) },
      )
    }
  }
}

@Composable
private fun PeerPillChip(
  label: String,
  selected: Boolean,
  textStyle: TextStyle,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .defaultMinSize(minHeight = 36.dp)
      .clip(Ork.Pill)
      .background(if (selected) Ork.FillOnSheet else Ork.Tile)
      .border(1.dp, if (selected) Ork.InkControl else Ork.Rule, Ork.Pill)
      .clickable(role = Role.RadioButton, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = textStyle,
      color = if (selected) Ork.Ink else Ork.InkCaption,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Instant bottom sheet container (`#0C0C0C`, `20.dp` top radius, `white/9%`
 * edge, navigation bar + IME safe padding).
 */
@Composable
fun OrkSheetContainer(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  maxHeight: Dp = 640.dp,
  scrimColor: Color = Ork.Scrim,
  content: @Composable ColumnScope.() -> Unit,
) {
  val scrimInteraction = remember { MutableInteractionSource() }
  val sheetInteraction = remember { MutableInteractionSource() }
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(scrimColor)
      .clickable(interactionSource = scrimInteraction, indication = null, onClick = onDismiss),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = maxHeight)
        .clip(Ork.SheetTop)
        .background(Ork.Raised)
        .border(1.dp, Ork.Edge, Ork.SheetTop)
        .clickable(interactionSource = sheetInteraction, indication = null, onClick = {})
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = Ork.Space.sheetGutter, vertical = 12.dp),
    ) {
      Box(
        modifier = Modifier
          .align(Alignment.CenterHorizontally)
          .padding(bottom = 12.dp)
          .width(36.dp)
          .height(4.dp)
          .clip(Ork.Pill)
          .background(Ork.InkDecor),
      )
      content()
    }
  }
}

/** Subtle inset block (`white/3.5%`, `12.dp` radius) for Geist Mono metadata or snippets. */
@Composable
fun OrkMonoInset(
  text: String,
  modifier: Modifier = Modifier,
  label: String? = null,
  maxLines: Int = Int.MAX_VALUE,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(Ork.Control)
      .background(Ork.Tile)
      .border(1.dp, Ork.Rule, Ork.Control)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      if (!label.isNullOrBlank()) {
        Text(
          text = label,
          style = Ork.Caption,
          color = Ork.InkCaption,
          modifier = Modifier.padding(bottom = 3.dp),
        )
      }
      Text(
        text = text,
        style = Ork.MonoSm,
        color = Ork.InkControl,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (trailing != null) {
      Spacer(Modifier.width(Ork.Space.sm))
      trailing()
    }
  }
}

/** Attached-context preview strip for QuickSend (`ACTION_SEND` / `ACTION_PROCESS_TEXT`). */
@Composable
fun OrkContextStrip(
  label: String,
  text: String,
  modifier: Modifier = Modifier,
  onClear: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(Ork.Control)
      .background(Ork.Tile)
      .border(1.dp, Ork.Rule, Ork.Control)
      .padding(start = 14.dp, end = if (onClear != null) 6.dp else 14.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = Ork.Caption,
        color = Ork.InkCaption,
        modifier = Modifier.padding(bottom = 3.dp),
      )
      Text(
        text = text,
        style = Ork.BodySm,
        color = Ork.InkControl,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (onClear != null) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(Ork.Pill)
          .clickable(role = Role.Button, onClick = onClear),
        contentAlignment = Alignment.Center,
      ) {
        OrkCloseIcon(color = Ork.InkCaption, size = 14.dp)
      }
    }
  }
}

/** Sleek composer bar with integrated single white `OrkPrimaryPill` action. */
@Composable
fun OrkComposerBar(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  actionText: String,
  actionEnabled: Boolean,
  onAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val focused by interactionSource.collectIsFocusedAsState()
  val barShape = RoundedCornerShape(24.dp)
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(barShape)
      .background(Ork.Tile)
      .border(1.dp, if (focused) Ork.ControlEdge else Ork.Rule, barShape)
      .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    Box(
      modifier = Modifier
        .weight(1f)
        .defaultMinSize(minHeight = 36.dp)
        .padding(vertical = 6.dp, horizontal = 2.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        maxLines = 4,
        textStyle = Ork.Body.copy(color = Ork.Ink),
        cursorBrush = SolidColor(Ork.Ink),
        interactionSource = interactionSource,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
          if (value.isEmpty()) {
            Text(
              text = placeholder,
              style = Ork.Body.copy(color = Ork.InkCaption),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          inner()
        },
      )
    }
    Spacer(Modifier.width(Ork.Space.tight))
    OrkPrimaryPill(
      text = actionText,
      onClick = onAction,
      enabled = actionEnabled,
      compact = true,
    )
  }
}

/** Flat hairline peer row for `MainActivity` Peers list. */
@Composable
fun OrkPeerRow(
  name: String,
  id: String,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val clickableMod = if (onClick != null) {
    Modifier.clickable(role = Role.Button, onClick = onClick)
  } else {
    Modifier
  }
  Row(
    modifier = modifier
      .fillMaxWidth()
      .then(clickableMod)
      .padding(vertical = 14.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = Ork.Space.sm)) {
      Text(
        text = name.ifBlank { id },
        style = Ork.Body,
        color = Ork.Ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = id,
        style = Ork.MonoSm,
        color = Ork.InkCaption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp),
      )
    }
    if (onClick != null) {
      OrkChevronRight(color = Ork.InkIcon, size = 16.dp)
    }
  }
}

/** Flat hairline row for Android system permission surfaces (Accessibility, Notifications). */
@Composable
fun OrkAccessRow(
  title: String,
  status: String,
  actionLabel: String,
  onAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = Ork.Space.sm)) {
      Text(text = title, style = Ork.Body, color = Ork.Ink)
      Text(
        text = status,
        style = Ork.Caption,
        color = Ork.InkCaption,
        modifier = Modifier.padding(top = 2.dp),
      )
    }
    OrkQuietPill(text = actionLabel, onClick = onAction, compact = true)
  }
}

/** Error message row in `--destructive` `#EF4444` with drawn alert icon and words. */
@Composable
fun OrkErrorLine(
  message: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Ork.Space.tight),
  ) {
    OrkAlertIcon(color = Ork.Destructive, size = 15.dp)
    Text(text = message, style = Ork.BodySm, color = Ork.Destructive)
  }
}

/** Corner-bracket QR viewfinder reticle matching orkestrate.space bracket geometry. */
@Composable
fun OrkScannerReticle(
  modifier: Modifier = Modifier,
  size: Dp = 220.dp,
  cornerLength: Dp = 22.dp,
  color: Color = Ork.Bracket,
) {
  Canvas(modifier = modifier.size(size)) {
    val strokePx = 1.5.dp.toPx()
    val len = cornerLength.toPx()
    val w = this.size.width
    val h = this.size.height
    val style = Stroke(width = strokePx, cap = StrokeCap.Square, join = StrokeJoin.Miter)
    val p = Path().apply {
      // Top-left
      moveTo(0f, len); lineTo(0f, 0f); lineTo(len, 0f)
      // Top-right
      moveTo(w - len, 0f); lineTo(w, 0f); lineTo(w, len)
      // Bottom-right
      moveTo(w, h - len); lineTo(w, h); lineTo(w - len, h)
      // Bottom-left
      moveTo(len, h); lineTo(0f, h); lineTo(0f, h - len)
    }
    drawPath(p, color = color, style = style)
  }
}

@Composable
fun OrkChevronRight(
  color: Color = Ork.InkIcon,
  size: Dp = 14.dp,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.5.dp.toPx()
    val w = drawContext.size.width
    val h = drawContext.size.height
    val p = Path().apply {
      moveTo(w * 0.36f, h * 0.22f)
      lineTo(w * 0.68f, h * 0.50f)
      lineTo(w * 0.36f, h * 0.78f)
    }
    drawPath(p, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}

@Composable
fun OrkCloseIcon(
  color: Color = Ork.InkIcon,
  size: Dp = 14.dp,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.5.dp.toPx()
    val a = drawContext.size.width * 0.24f
    val b = drawContext.size.width * 0.76f
    drawLine(color, Offset(a, a), Offset(b, b), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(b, a), Offset(a, b), strokeWidth = stroke, cap = StrokeCap.Round)
  }
}

@Composable
fun OrkAlertIcon(
  color: Color = Ork.Destructive,
  size: Dp = 15.dp,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.4.dp.toPx()
    val w = drawContext.size.width
    val h = drawContext.size.height
    val r = (drawContext.size.minDimension - stroke) / 2f
    val c = Offset(w / 2f, h / 2f)
    drawCircle(color = color, radius = r, center = c, style = Stroke(width = stroke))
    drawLine(
      color = color,
      start = Offset(c.x, c.y - r * 0.42f),
      end = Offset(c.x, c.y + r * 0.14f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    drawCircle(
      color = color,
      radius = stroke * 0.55f,
      center = Offset(c.x, c.y + r * 0.46f),
    )
  }
}
