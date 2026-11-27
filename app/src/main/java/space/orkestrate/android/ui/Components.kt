package space.orkestrate.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import space.orkestrate.android.AgentEntry

@Composable
fun OrkTwoToneHeading(
  lead: String,
  rest: String,
  modifier: Modifier = Modifier,
  style: TextStyle = Ork.Display,
) {
  Text(
    text = buildAnnotatedString {
      withStyle(SpanStyle(color = Ork.Ink)) { append(lead) }
      append("\n")
      withStyle(SpanStyle(color = Ork.InkMuted)) { append(rest) }
    },
    style = style,
    modifier = modifier,
  )
}

@Composable
fun OrkHairline(modifier: Modifier = Modifier) {
  HorizontalDivider(modifier = modifier, thickness = 1.dp, color = Ork.Rule)
}

@Composable
fun OrkSectionLabel(title: String, modifier: Modifier = Modifier) {
  Text(text = title, style = Ork.Caption, color = Ork.InkCaption, modifier = modifier)
}

@Composable
fun OrkPrimaryPill(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  compact: Boolean = false,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = Ork.PillShape,
    contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 20.dp, vertical = if (compact) 8.dp else 12.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = Ork.Ink,
      contentColor = Ork.Canvas,
      disabledContainerColor = Ork.FillQuiet,
      disabledContentColor = Ork.InkCaption,
    ),
    modifier = modifier,
  ) {
    Text(text = text, style = Ork.ButtonLabel)
  }
}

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
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = Ork.PillShape,
    border = BorderStroke(1.dp, if (destructive) Ork.Destructive.copy(alpha = 0.4f) else Ork.Edge),
    contentPadding = PaddingValues(horizontal = if (compact) 14.dp else 18.dp, vertical = if (compact) 8.dp else 11.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = if (onSheet) Ork.FillOnSheet else Ork.FillQuiet,
      contentColor = if (destructive) Ork.Destructive else Ork.InkControl,
      disabledContainerColor = Ork.Tile,
      disabledContentColor = Ork.InkMuted,
    ),
    modifier = modifier,
  ) {
    Text(text = text, style = Ork.ButtonLabel)
  }
}

@Composable
fun OrkTextAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = Ork.InkCaption,
) {
  Text(
    text = text,
    style = Ork.Label,
    color = color,
    modifier = modifier
      .clip(Ork.PillShape)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 6.dp),
  )
}

@Composable
fun OrkField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  isMono: Boolean = false,
  isSecret: Boolean = false,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(text = label, style = Ork.Caption, color = Ork.InkCaption)
    Spacer(Modifier.height(6.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(Ork.ControlShape)
        .background(Ork.Tile)
        .border(1.dp, Ork.Edge, Ork.ControlShape)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
      if (value.isEmpty() && placeholder.isNotEmpty()) {
        Text(text = placeholder, style = if (isMono) Ork.Mono else Ork.BodySm, color = Ork.InkMuted)
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = (if (isMono) Ork.Mono else Ork.BodySm).copy(color = Ork.Ink),
        cursorBrush = SolidColor(Ork.Ink),
        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
fun OrkSwitchRow(
  label: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = label, style = Ork.BodySm, color = Ork.Ink)
      Spacer(Modifier.height(2.dp))
      Text(text = description, style = Ork.Caption, color = Ork.InkBody)
    }
    Spacer(Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = Ork.Canvas,
        checkedTrackColor = Ork.Ink,
        uncheckedThumbColor = Ork.InkCaption,
        uncheckedTrackColor = Ork.FillQuiet,
        uncheckedBorderColor = Ork.Edge,
      ),
    )
  }
}

@Composable
fun OrkAgentPillRow(
  agents: List<AgentEntry>,
  selectedId: String,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    for (agent in agents) {
      val selected = agent.id == selectedId
      Box(
        modifier = Modifier
          .clip(Ork.PillShape)
          .background(if (selected) Ork.FillOnSheet else Color.Transparent)
          .border(1.dp, if (selected) Ork.InkControl else Ork.Edge, Ork.PillShape)
          .clickable { onSelect(agent.id) }
          .padding(horizontal = 14.dp, vertical = 7.dp),
      ) {
        Text(
          text = agent.id,
          style = Ork.MonoSm,
          color = if (selected) Ork.Ink else Ork.InkCaption,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
fun OrkComposerBar(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  sending: Boolean,
  onSend: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(Ork.PillShape)
      .background(Ork.Tile)
      .border(1.dp, Ork.ControlEdge, Ork.PillShape)
      .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(modifier = Modifier.weight(1f)) {
      if (value.isEmpty()) {
        Text(text = placeholder, style = Ork.BodySm, color = Ork.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        maxLines = 4,
        textStyle = Ork.BodySm.copy(color = Ork.Ink),
        cursorBrush = SolidColor(Ork.Ink),
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Spacer(Modifier.width(8.dp))
    OrkPrimaryPill(
      text = if (sending) "..." else "Send",
      onClick = onSend,
      enabled = !sending && value.isNotBlank(),
      compact = true,
    )
  }
}

@Composable
fun OrkSheet(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Ork.Scrim)
      .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onDismiss),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .clip(Ork.PanelShape)
        .background(Ork.Raised)
        .border(1.dp, Ork.Edge, Ork.PanelShape)
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
      Box(
        modifier = Modifier
          .align(Alignment.CenterHorizontally)
          .width(36.dp)
          .height(4.dp)
          .clip(Ork.PillShape)
          .background(Ork.InkDecor),
      )
      Spacer(Modifier.height(14.dp))
      content()
    }
  }
}

@Composable
fun OrkContextStrip(
  label: String,
  text: String,
  onClear: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(Ork.ControlShape)
      .background(Ork.Tile)
      .border(1.dp, Ork.Edge, Ork.ControlShape)
      .padding(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = label, style = Ork.Caption, color = Ork.InkCaption)
      Spacer(Modifier.height(4.dp))
      Text(text = text, style = Ork.BodySm, color = Ork.InkControl, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    if (onClear != null) {
      Spacer(Modifier.width(8.dp))
      OrkTextAction(text = "Clear", onClick = onClear)
    }
  }
}

@Composable
fun OrkErrorLine(message: String, modifier: Modifier = Modifier) {
  Text(text = message, style = Ork.Caption, color = Ork.Destructive, modifier = modifier)
}

@Composable
fun OrkScannerReticle(modifier: Modifier = Modifier, size: Dp = 220.dp) {
  Canvas(modifier = modifier.size(size)) {
    val c = Ork.Bracket
    val len = 24.dp.toPx()
    val sw = 2.dp.toPx()
    val w = this.size.width
    val h = this.size.height
    drawLine(c, Offset(0f, 0f), Offset(len, 0f), sw, StrokeCap.Round)
    drawLine(c, Offset(0f, 0f), Offset(0f, len), sw, StrokeCap.Round)
    drawLine(c, Offset(w - len, 0f), Offset(w, 0f), sw, StrokeCap.Round)
    drawLine(c, Offset(w, 0f), Offset(w, len), sw, StrokeCap.Round)
    drawLine(c, Offset(0f, h - len), Offset(0f, h), sw, StrokeCap.Round)
    drawLine(c, Offset(0f, h), Offset(len, h), sw, StrokeCap.Round)
    drawLine(c, Offset(w - len, h), Offset(w, h), sw, StrokeCap.Round)
    drawLine(c, Offset(w, h - len), Offset(w, h), sw, StrokeCap.Round)
  }
}
