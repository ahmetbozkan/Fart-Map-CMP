package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.runtime.Composable
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_carousel_within_hour
import com.ahmetbozkan.fartmap.resources.map_distance_km
import com.ahmetbozkan.fartmap.resources.map_distance_km_description
import com.ahmetbozkan.fartmap.resources.map_distance_under_km
import com.ahmetbozkan.fartmap.resources.map_distance_under_km_description
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Hour-level age for the carousel and the sheet: nothing finer than "within the hour" (journey decision 3). */
@Composable
fun FartAge.hourLevelText(): String =
    if (unit == AgeUnit.JUST_NOW || unit == AgeUnit.MINUTES) {
        stringResource(Res.string.map_carousel_within_hour)
    } else {
        agoText()
    }

/** "< 1 km" or "~3 km". */
@Composable
fun DistanceBucket.text(): String = when (this) {
    DistanceBucket.UnderOneKm -> stringResource(Res.string.map_distance_under_km)
    is DistanceBucket.Km -> pluralStringResource(Res.plurals.map_distance_km, km, km)
}

/** The distance as a screen reader says it ("less than 1 kilometre away"). */
@Composable
fun DistanceBucket.spoken(): String = when (this) {
    DistanceBucket.UnderOneKm -> stringResource(Res.string.map_distance_under_km_description)
    is DistanceBucket.Km -> pluralStringResource(Res.plurals.map_distance_km_description, km, km)
}
