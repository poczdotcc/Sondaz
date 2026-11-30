package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.VoterRecord
import com.example.data.model.Ward47SampleData
import com.example.ui.theme.DsaBlack
import com.example.ui.theme.DsaBlackTint1
import com.example.ui.theme.DsaBlackTint2
import com.example.ui.theme.DsaBlackTint4
import com.example.ui.theme.DsaDarkCanvas
import com.example.ui.theme.DsaRed
import com.example.ui.theme.DsaRedTint2
import com.example.ui.theme.DsaRedTint4
import com.example.ui.theme.DsaWhite
import com.example.ui.theme.LocalSondazColors
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlin.math.roundToInt

private const val PLACEHOLDER_MAPS_KEY = "MY_MAPS_API_KEY"

@Composable
fun TurfMapScreen(
    profile: CaptainProfile,
    voters: List<VoterRecord>,
    onOpenPollForVoter: (VoterRecord) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current

    val hasMapsApiKey = remember {
        val key = BuildConfig.MAPS_API_KEY.trim()
        key.isNotBlank() && key != PLACEHOLDER_MAPS_KEY
    }

    var selectedVoterId by remember(voters) {
        mutableStateOf(voters.firstOrNull()?.id)
    }
    val selectedVoter = remember(voters, selectedVoterId) {
        voters.firstOrNull { it.id == selectedVoterId } ?: voters.firstOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Turf Header & Legend
        Card(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, sondazColors.cardBorder),
            colors = CardDefaults.cardColors(containerColor = DsaBlack),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = null,
                            tint = DsaRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WARD ${profile.wardNumber} • PRECINCT ${profile.precinctNumber} TURF",
                            style = MaterialTheme.typography.titleMedium,
                            color = DsaWhite
                        )
                    }
                    Surface(
                        color = DsaRed,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${voters.size} DOORS",
                            style = MaterialTheme.typography.labelSmall,
                            color = DsaWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MapLegendDot(color = DsaRed, label = "Polled")
                    MapLegendDot(color = DsaWhite, label = "To Knock")
                    MapLegendDot(color = DsaBlackTint4, label = "Not Home / Other")
                }
            }
        }

        // Interactive Map Container
        Card(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, sondazColors.cardBorder),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("turf_map_container")
        ) {
            if (hasMapsApiKey) {
                LiveGoogleTurfMap(
                    voters = voters,
                    selectedVoter = selectedVoter,
                    onSelectVoter = { selectedVoterId = it.id }
                )
            } else {
                InteractiveWard47StreetMap(
                    voters = voters,
                    selectedVoterId = selectedVoter?.id,
                    onSelectVoter = { selectedVoterId = it.id }
                )
            }
        }

        // Selected Door Preview & Actions
        if (selectedVoter != null) {
            Card(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, sondazColors.cardBorder),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("map_selected_voter_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedVoter.fullName,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.onSurface
                            )
                            Text(
                                text = selectedVoter.formattedAddress,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (selectedVoter.parsedStatus == DoorStatus.POLLED) DsaRed else sondazColors.accentChipBg,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = selectedVoter.parsedStatus.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedVoter.parsedStatus == DoorStatus.POLLED) DsaWhite else sondazColors.accentChipContent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onOpenPollForVoter(selectedVoter) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DsaRed,
                                contentColor = DsaWhite
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("map_knock_poll_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DoorFront,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Knock & Poll",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val encodedAddr = Uri.encode(selectedVoter.formattedAddress)
                                val geoUri = Uri.parse(
                                    "geo:${selectedVoter.latitude},${selectedVoter.longitude}?q=$encodedAddr"
                                )
                                val intent = Intent(Intent.ACTION_VIEW, geoUri)
                                runCatching { context.startActivity(intent) }
                            },
                            border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .testTag("map_directions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsWalk,
                                contentDescription = "Walking directions in Google Maps",
                                tint = colors.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Directions",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGoogleTurfMap(
    voters: List<VoterRecord>,
    selectedVoter: VoterRecord?,
    onSelectVoter: (VoterRecord) -> Unit
) {
    val startPosition = remember(voters) {
        val anchor = voters.firstOrNull()
        LatLng(
            anchor?.latitude ?: Ward47SampleData.CENTER_LAT,
            anchor?.longitude ?: Ward47SampleData.CENTER_LNG
        )
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(startPosition, 16.5f)
    }

    LaunchedEffect(selectedVoter?.id) {
        selectedVoter?.let {
            cameraPositionState.position = CameraPosition.fromLatLngZoom(
                LatLng(it.latitude, it.longitude),
                17f
            )
        }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        uiSettings = MapUiSettings(
            zoomControlsEnabled = true,
            compassEnabled = true,
            mapToolbarEnabled = true
        )
    ) {
        voters.forEach { voter ->
            val hue = when (voter.parsedStatus) {
                DoorStatus.POLLED -> BitmapDescriptorFactory.HUE_RED
                DoorStatus.NOT_VISITED -> BitmapDescriptorFactory.HUE_ORANGE
                DoorStatus.NOT_HOME -> BitmapDescriptorFactory.HUE_AZURE
                else -> BitmapDescriptorFactory.HUE_VIOLET
            }
            Marker(
                state = MarkerState(position = LatLng(voter.latitude, voter.longitude)),
                title = voter.fullName,
                snippet = "${voter.streetAddress} ${voter.unit} • ${voter.parsedStatus.label}",
                icon = BitmapDescriptorFactory.defaultMarker(hue),
                onClick = {
                    onSelectVoter(voter)
                    false
                }
            )
        }
    }
}

@Composable
private fun InteractiveWard47StreetMap(
    voters: List<VoterRecord>,
    selectedVoterId: String?,
    onSelectVoter: (VoterRecord) -> Unit
) {
    val isDark = LocalSondazColors.current.isDark
    val mapBg = if (isDark) DsaDarkCanvas else Color(0xFFF6F2F2)
    val streetColor = if (isDark) DsaBlackTint1 else Color(0xFFE3DCDC)
    val avenueColor = if (isDark) DsaBlackTint2 else Color(0xFFD2C7C7)
    val routeColor = if (isDark) DsaRed else DsaRedTint2

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(mapBg)
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val lats = voters.map { it.latitude }
        val lngs = voters.map { it.longitude }
        val minLat = (lats.minOrNull() ?: (Ward47SampleData.CENTER_LAT - 0.002)) - 0.0008
        val maxLat = (lats.maxOrNull() ?: (Ward47SampleData.CENTER_LAT + 0.002)) + 0.0008
        val minLng = (lngs.minOrNull() ?: (Ward47SampleData.CENTER_LNG - 0.002)) - 0.0010
        val maxLng = (lngs.maxOrNull() ?: (Ward47SampleData.CENTER_LNG + 0.002)) + 0.0010

        fun project(lat: Double, lng: Double): Offset {
            val nx = ((lng - minLng) / (maxLng - minLng).coerceAtLeast(0.0005)).toFloat()
            val ny = (1.0 - (lat - minLat) / (maxLat - minLat).coerceAtLeast(0.0005)).toFloat()
            val padX = widthPx * 0.14f
            val padY = heightPx * 0.18f
            return Offset(
                x = padX + nx * (widthPx - padX * 2f),
                y = padY + ny * (heightPx - padY * 2f)
            )
        }

        // Chicago 47th Ward Precinct 14 Street Grid Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Draw N-S streets (Ravenswood, Paulina, Ashland)
            listOf(0.20f, 0.52f, 0.84f).forEach { frac ->
                drawLine(
                    color = avenueColor,
                    start = Offset(size.width * frac, 0f),
                    end = Offset(size.width * frac, size.height),
                    strokeWidth = 10f
                )
            }
            // Draw E-W streets (Leland, Wilson, Montrose)
            listOf(0.24f, 0.56f, 0.82f).forEach { frac ->
                drawLine(
                    color = streetColor,
                    start = Offset(0f, size.height * frac),
                    end = Offset(size.width, size.height * frac),
                    strokeWidth = 9f
                )
            }

            // Draw canvassing walk-list route between sequential doors
            val pts = voters.map { project(it.latitude, it.longitude) }
            for (i in 0 until pts.lastIndex) {
                drawLine(
                    color = routeColor,
                    start = pts[i],
                    end = pts[i + 1],
                    strokeWidth = 4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            }
        }

        // Street labels
        StreetTag(
            text = "W LELAND AVE",
            modifier = Modifier.align(Alignment.TopStart).padding(top = 12.dp, start = 12.dp)
        )
        StreetTag(
            text = "N PAULINA ST",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
        )
        StreetTag(
            text = "W WILSON AVE",
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 44.dp, start = 12.dp)
        )

        // Interactive Voter Door Pins
        voters.forEachIndexed { index, voter ->
            val pos = project(voter.latitude, voter.longitude)
            val isSelected = voter.id == selectedVoterId
            val pinColor = when (voter.parsedStatus) {
                DoorStatus.POLLED -> DsaRed
                DoorStatus.NOT_VISITED -> DsaWhite
                else -> DsaBlackTint2
            }
            val pinContentColor = when (voter.parsedStatus) {
                DoorStatus.NOT_VISITED -> DsaBlack
                else -> DsaWhite
            }

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pos.x - 24.dp.toPx()).roundToInt(),
                            y = (pos.y - 24.dp.toPx()).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .clickable { onSelectVoter(voter) }
                    .testTag("map_pin_${voter.id}"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = pinColor,
                    shape = CircleShape,
                    border = BorderStroke(
                        width = if (isSelected) 3.dp else 2.dp,
                        color = if (isSelected) DsaRed else DsaBlack
                    ),
                    shadowElevation = if (isSelected) 8.dp else 3.dp,
                    modifier = Modifier.size(if (isSelected) 38.dp else 32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = voter.fullName,
                                tint = pinContentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = pinContentColor
                            )
                        }
                    }
                }
            }
        }

        // Informative pill for live Google Maps Platform tiles
        Surface(
            color = DsaBlack.copy(alpha = 0.88f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(10.dp)
        ) {
            Text(
                text = "Precinct Turf Grid • Set MAPS_API_KEY in AI Studio Secrets for live Google Maps tiles",
                style = MaterialTheme.typography.labelSmall,
                color = DsaWhite,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun StreetTag(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MapLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = DsaRedTint4
        )
    }
}
