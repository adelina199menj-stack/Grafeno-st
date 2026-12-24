package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledDivider
import com.example.ui.theme.StyledProgressRing

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onSkipAuth: () -> Unit,
    modifier: Modifier = Modifier,
    suppressAutoSignIn: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val tokens = LocalAppDesign.current
    val c = tokens.colors

    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val authCancelledMessage = stringResource(R.string.auth_error_cancelled)
    var expandedCardIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(suppressAutoSignIn) {
        if (suppressAutoSignIn) {
            isCheckingAutoSignIn = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(c.bgTop, c.bgMid, c.bgBottom),
                    ),
                )
                if (tokens.elevation.useAmbientMesh) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                c.ambientGlowPrimary.copy(alpha = 0.42f),
                                c.ambientGlowSecondary.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.42f, -size.height * 0.08f),
                            radius = size.maxDimension * 0.68f,
                        ),
                        center = Offset(size.width * 0.42f, -size.height * 0.08f),
                        radius = size.maxDimension * 0.68f,
                    )
                    val primaryArcRadius = size.width * 0.92f
                    val primaryArcCenter = Offset(size.width * 0.12f, -size.height * 0.14f)
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.16f to c.primaryAccent.copy(alpha = 0.72f),
                            0.32f to c.secondaryAccent.copy(alpha = 0.36f),
                            0.48f to Color.Transparent,
                            1.0f to Color.Transparent,
                            center = primaryArcCenter,
                        ),
                        radius = primaryArcRadius,
                        center = primaryArcCenter,
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .safeDrawingPadding()
                .padding(horizontal = tokens.spacing.screenHorizontal + 8.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                GrafenoLogoMark(modifier = Modifier.size(86.dp))

                Spacer(modifier = Modifier.height(22.dp))

                val brandPrimary = stringResource(R.string.auth_brand_primary)
                val brandAccent = stringResource(R.string.auth_brand_accent)
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = c.textPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        ) {
                            append(brandPrimary)
                            append(" ")
                        }
                        withStyle(
                            SpanStyle(
                                brush = Brush.linearGradient(
                                    colors = listOf(c.primaryAccent, c.secondaryAccent),
                                ),
                                fontWeight = FontWeight.Bold,
                            ),
                        ) {
                            append(brandAccent)
                        }
                    },
                    style = TextStyle(
                        fontSize = 36.sp,
                        letterSpacing = (-0.6).sp,
                        textAlign = TextAlign.Center,
                        fontFamily = MaterialTheme.typography.displaySmall.fontFamily,
                    ),
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                val titlePrefix = stringResource(R.string.auth_title_prefix)
                val titleHighlight = stringResource(R.string.auth_title_highlight)
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = c.textPrimary, fontWeight = FontWeight.SemiBold)) {
                            append(titlePrefix)
                        }
                        withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.SemiBold)) {
                            append(titleHighlight)
                        }
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                    ),
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    ),
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 336.dp),
                )

                Spacer(modifier = Modifier.height(26.dp))

                AuthFeatureGlassCard(
                    icon = Icons.Rounded.LiveTv,
                    accentColor = c.badgeBlue,
                    title = stringResource(R.string.auth_card_streaming_title),
                    subtitle = stringResource(R.string.auth_card_streaming_subtitle),
                    expandedDetail = stringResource(R.string.auth_card_streaming_detail),
                    expanded = expandedCardIndex == 0,
                    onClick = {
                        expandedCardIndex = if (expandedCardIndex == 0) null else 0
                    },
                    testTag = "auth_feature_streaming_card",
                )

                Spacer(modifier = Modifier.height(14.dp))

                AuthFeatureGlassCard(
                    icon = Icons.Rounded.VerifiedUser,
                    accentColor = c.badgeViolet,
                    title = stringResource(R.string.auth_card_privacy_title),
                    subtitle = stringResource(R.string.auth_card_privacy_subtitle),
                    expandedDetail = stringResource(R.string.auth_card_privacy_detail),
                    expanded = expandedCardIndex == 1,
                    onClick = {
                        expandedCardIndex = if (expandedCardIndex == 1) null else 1
                    },
                    testTag = "auth_feature_privacy_card",
                )

                Spacer(modifier = Modifier.height(22.dp))

                AnimatedVisibility(visible = errorMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        shape = tokens.shapes.cardCompact,
                        color = c.errorRed.copy(alpha = 0.14f),
                        border = BorderStroke(tokens.elevation.borderWidth, c.errorRed.copy(alpha = 0.50f)),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.errorRed,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                val buttonBusy = isCheckingAutoSignIn || isSigningIn
                GoogleGradientContinueButton(
                    busy = buttonBusy,
                    label = when {
                        isCheckingAutoSignIn -> stringResource(R.string.auth_checking_session)
                        isSigningIn -> stringResource(R.string.auth_signing_in)
                        else -> stringResource(R.string.auth_sign_in_google)
                    },
                    onClick = {
                        if (buttonBusy) return@GoogleGradientContinueButton
                        errorMessage = null
                        isSigningIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isSigningIn = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isSigningIn = false
                                errorMessage = authCancelledMessage
                            },
                        )
                    },
                    modifier = Modifier.testTag("google_sign_in_button"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                SkipAuthRow(
                    enabled = !isSigningIn,
                    label = stringResource(R.string.auth_skip_for_now),
                    onClick = onSkipAuth,
                    modifier = Modifier.testTag("skip_auth_button"),
                )
            }
        }
    }
}

@Composable
private fun GrafenoLogoMark(modifier: Modifier = Modifier) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val markShape = tokens.shapes.panel
    Box(
        modifier = modifier
            .then(
                if (tokens.elevation.useHardShadow) {
                    Modifier
                } else {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = markShape,
                        ambientColor = c.primaryAccent.copy(alpha = 0.40f),
                        spotColor = c.secondaryAccent.copy(alpha = 0.45f),
                    )
                },
            )
            .clip(markShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(c.surfaceContainerHigh, c.bgBottom),
                ),
            )
            .border(
                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.elevation.borderWidth else 1.4.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.primaryAccent.copy(alpha = 0.85f),
                        if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.secondaryAccent.copy(alpha = 0.55f),
                    ),
                ),
                shape = markShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.56f)) {
            val w = size.width
            val h = size.height
            val strokeWidth = w * 0.23f
            val inset = strokeWidth * 0.52f
            val arcSize = Size(w - inset * 2f, h - inset * 2f)

            val brandGradient = Brush.linearGradient(
                colors = listOf(c.primaryAccent, c.secondaryAccent),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            )

            drawArc(
                brush = brandGradient,
                startAngle = 32f,
                sweepAngle = 285f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                ),
            )

            val wedgePath = Path().apply {
                moveTo(w * 0.48f, h * 0.48f)
                lineTo(w * 0.90f, h * 0.48f)
                lineTo(w * 0.90f, h * 0.69f)
                lineTo(w * 0.63f, h * 0.69f)
                close()
            }
            drawPath(
                path = wedgePath,
                brush = Brush.linearGradient(
                    colors = listOf(c.primaryAccent, c.secondaryAccent),
                    start = Offset(w * 0.48f, h * 0.48f),
                    end = Offset(w * 0.90f, h * 0.72f),
                ),
            )
        }
    }
}

@Composable
private fun AuthFeatureGlassCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    expandedDetail: String,
    expanded: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "feature_card_chevron",
    )

    StyledCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .testTag(testTag),
        selected = expanded,
        borderColor = if (expanded) accentColor else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = tokens.shapes.badge,
                    color = accentColor.copy(alpha = if (tokens.isDark) 0.18f else 0.14f),
                    border = BorderStroke(
                        width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                        color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else accentColor.copy(alpha = 0.65f),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = c.textPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                        ),
                        color = c.textSecondary,
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = c.textMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    StyledDivider()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = expandedDetail,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                        ),
                        color = c.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GoogleGradientContinueButton(
    busy: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors

    StyledButton(
        onClick = onClick,
        enabled = !busy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (busy) {
            StyledProgressRing(
                size = 20.dp,
                strokeWidth = 2.2.dp,
                accentColor = c.onPrimaryAccent,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        } else {
            GoogleRingMark(
                tint = c.onPrimaryAccent,
                modifier = Modifier.size(30.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(c.onPrimaryAccent.copy(alpha = 0.35f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun GoogleRingMark(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.58f)) {
            val w = size.width
            val h = size.height
            val stroke = w * 0.24f
            val inset = stroke * 0.5f

            drawArc(
                color = tint,
                startAngle = 20f,
                sweepAngle = 295f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2f, h - inset * 2f),
                style = Stroke(width = stroke, cap = StrokeCap.Butt, join = StrokeJoin.Round),
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.52f, h * 0.52f),
                end = Offset(w * 0.94f, h * 0.52f),
                strokeWidth = stroke,
                cap = StrokeCap.Butt,
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.85f, h * 0.50f),
                end = Offset(w * 0.85f, h * 0.72f),
                strokeWidth = stroke,
                cap = StrokeCap.Butt,
            )
        }
    }
}

@Composable
private fun SkipAuthRow(
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(tokens.shapes.button)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(tokens.elevation.dividerThickness)
                .background(c.dividerSubtle),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = c.textMuted,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(tokens.elevation.dividerThickness)
                .background(c.dividerSubtle),
        )
    }
}
