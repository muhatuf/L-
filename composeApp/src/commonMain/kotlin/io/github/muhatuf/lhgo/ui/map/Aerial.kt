package io.github.muhatuf.lhgo.ui.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.muhatuf.lhgo.i18n.t

/*
 * The 1950s over today's map: IGN's aerial photographs of 1950-1965, when
 * the city was being rebuilt, laid over the map (see CityMap's `aerial`).
 * They come from IGN's servers, so they need a connection.
 */

/** The "1950" switch laid on a map. */
@Composable
fun AerialToggle(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    val state = if (on) t("photos de 1950 affichées", "1950 photos shown") else t("photos de 1950 masquées", "1950 photos hidden")
    Surface(
        onClick = onToggle, shape = RoundedCornerShape(50), shadowElevation = 4.dp,
        color = if (on) accent else MaterialTheme.colorScheme.surface,
        contentColor = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { role = Role.Switch; stateDescription = state },
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, t("Vue aérienne des années 1950", "1950s aerial view"), Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("1950", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

/** Today on the left, the 1950s on the right: how much of the old photographs shows. */
@Composable
fun AerialSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Aujourd'hui", "Today"), style = MaterialTheme.typography.labelMedium)
            Slider(
                value = value, onValueChange = onChange, valueRange = 0f..1f,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            Text(t("Années 50", "1950s"), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            t("Photos aériennes IGN de 1950-1965 : la ville en reconstruction. Chargées en ligne.",
              "IGN aerial photos from 1950-1965: the city being rebuilt. Loaded online."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
