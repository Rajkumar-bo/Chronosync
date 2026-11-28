package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Core obsidian & editorial light foundations
val ObsidianBg = Color(0xFF0A0F1E)
val ObsidianSurface = Color(0xFF11182B)
val ObsidianSurfaceHigh = Color(0xFF1A233A)
val ObsidianOutline = Color(0xFF2B3754)
val ObsidianOnSurface = Color(0xFFF1F5F9)
val ObsidianOnSurfaceMuted = Color(0xFF94A3B8)

val EditorialLightBg = Color(0xFFF6F8FC)
val EditorialLightSurface = Color(0xFFFFFFFF)
val EditorialLightSurfaceHigh = Color(0xFFEAF0F9)
val EditorialLightOutline = Color(0xFFCBD5E1)
val EditorialLightOnSurface = Color(0xFF0F172A)
val EditorialLightOnSurfaceMuted = Color(0xFF475569)

val DefaultPrimary = Color(0xFF3B82F6)
val DefaultSecondary = Color(0xFF14B8A6)
val DefaultTertiary = Color(0xFFF59E0B)
val ErrorRed = Color(0xFFEF4444)
val SuccessGreen = Color(0xFF10B981)

data class ResolvedColor(
    val canonicalName: String,
    val color: Color,
    val exactMatch: Boolean
)

/**
 * Rich natural-language color name resolver allowing users to color any section
 * of the app simply by typing a color name (e.g., "coral", "midnight blue", "emerald", "gold").
 */
object NamedColorPalette {
    val quickSuggestions = listOf(
        "Cobalt", "Coral", "Emerald", "Amber", "Cyan", "Violet",
        "Crimson", "Teal", "Magenta", "Gold", "Indigo", "Sunset Orange",
        "Mint", "Rose", "Lavender", "Sky Blue", "Slate", "Forest Green"
    )

    private val namedColors: Map<String, Pair<String, Color>> = linkedMapOf(
        // Blues
        "blue" to ("Blue" to Color(0xFF2563EB)),
        "cobalt" to ("Cobalt" to Color(0xFF2563EB)),
        "royal blue" to ("Royal Blue" to Color(0xFF3B82F6)),
        "sky blue" to ("Sky Blue" to Color(0xFF0EA5E9)),
        "sky" to ("Sky Blue" to Color(0xFF0EA5E9)),
        "light blue" to ("Light Blue" to Color(0xFF38BDF8)),
        "baby blue" to ("Baby Blue" to Color(0xFF7DD3FC)),
        "navy" to ("Navy" to Color(0xFF1E3A8A)),
        "navy blue" to ("Navy Blue" to Color(0xFF1E3A8A)),
        "midnight blue" to ("Midnight Blue" to Color(0xFF1D4ED8)),
        "midnight" to ("Midnight Blue" to Color(0xFF1D4ED8)),
        "dark blue" to ("Dark Blue" to Color(0xFF1E40AF)),
        "sapphire" to ("Sapphire" to Color(0xFF1D4ED8)),
        "azure" to ("Azure" to Color(0xFF0284C7)),
        "cerulean" to ("Cerulean" to Color(0xFF0369A1)),
        "steel blue" to ("Steel Blue" to Color(0xFF4682B4)),
        "ocean" to ("Ocean" to Color(0xFF0284C7)),
        "ocean blue" to ("Ocean Blue" to Color(0xFF0284C7)),
        "denim" to ("Denim" to Color(0xFF2B6CB0)),
        "electric blue" to ("Electric Blue" to Color(0xFF00A8FF)),
        "periwinkle" to ("Periwinkle" to Color(0xFF818CF8)),
        "cornflower" to ("Cornflower" to Color(0xFF6495ED)),
        "ice blue" to ("Ice Blue" to Color(0xFF67E8F9)),
        "dodger blue" to ("Dodger Blue" to Color(0xFF1E90FF)),

        // Cyans & Teals
        "cyan" to ("Cyan" to Color(0xFF06B6D4)),
        "aqua" to ("Aqua" to Color(0xFF00BCD4)),
        "aquamarine" to ("Aquamarine" to Color(0xFF2DD4BF)),
        "turquoise" to ("Turquoise" to Color(0xFF14B8A6)),
        "teal" to ("Teal" to Color(0xFF0D9488)),
        "dark teal" to ("Dark Teal" to Color(0xFF0F766E)),
        "seafoam" to ("Seafoam" to Color(0xFF34D399)),

        // Greens
        "green" to ("Green" to Color(0xFF16A34A)),
        "emerald" to ("Emerald" to Color(0xFF10B981)),
        "mint" to ("Mint" to Color(0xFF34D399)),
        "mint green" to ("Mint Green" to Color(0xFF34D399)),
        "jade" to ("Jade" to Color(0xFF059669)),
        "forest" to ("Forest Green" to Color(0xFF15803D)),
        "forest green" to ("Forest Green" to Color(0xFF15803D)),
        "dark green" to ("Dark Green" to Color(0xFF166534)),
        "light green" to ("Light Green" to Color(0xFF4ADE80)),
        "lime" to ("Lime" to Color(0xFF84CC16)),
        "lime green" to ("Lime Green" to Color(0xFF65A30D)),
        "neon green" to ("Neon Green" to Color(0xFF22C55E)),
        "sage" to ("Sage" to Color(0xFF6B8E6B)),
        "olive" to ("Olive" to Color(0xFF65A30D)),
        "olive green" to ("Olive Green" to Color(0xFF556B2F)),
        "moss" to ("Moss" to Color(0xFF4D7C0F)),
        "chartreuse" to ("Chartreuse" to Color(0xFF84CC16)),
        "pistachio" to ("Pistachio" to Color(0xFF86EFAC)),
        "pine" to ("Pine" to Color(0xFF14532D)),

        // Reds, Corals, Pinks, Roses
        "red" to ("Red" to Color(0xFFDC2626)),
        "crimson" to ("Crimson" to Color(0xFFE11D48)),
        "scarlet" to ("Scarlet" to Color(0xFFEF4444)),
        "ruby" to ("Ruby" to Color(0xFFBE123C)),
        "cherry" to ("Cherry" to Color(0xFFE11D48)),
        "maroon" to ("Maroon" to Color(0xFF881337)),
        "burgundy" to ("Burgundy" to Color(0xFF9F1239)),
        "wine" to ("Wine" to Color(0xFF7F1D1D)),
        "brick" to ("Brick Red" to Color(0xFFB91C1C)),
        "dark red" to ("Dark Red" to Color(0xFF991B1B)),
        "coral" to ("Coral" to Color(0xFFFF6B57)),
        "salmon" to ("Salmon" to Color(0xFFFA8072)),
        "rose" to ("Rose" to Color(0xFFF43F5E)),
        "rose gold" to ("Rose Gold" to Color(0xFFE89B93)),
        "pink" to ("Pink" to Color(0xFFEC4899)),
        "hot pink" to ("Hot Pink" to Color(0xFFDB2777)),
        "light pink" to ("Light Pink" to Color(0xFFF472B6)),
        "baby pink" to ("Baby Pink" to Color(0xFFF9A8D4)),
        "blush" to ("Blush" to Color(0xFFFB7185)),
        "fuchsia" to ("Fuchsia" to Color(0xFFD946EF)),
        "magenta" to ("Magenta" to Color(0xFFD946EF)),
        "berry" to ("Berry" to Color(0xFFA21CAF)),
        "raspberry" to ("Raspberry" to Color(0xFFBE185D)),

        // Oranges & Yellows
        "orange" to ("Orange" to Color(0xFFF97316)),
        "sunset" to ("Sunset Orange" to Color(0xFFFB7185)),
        "sunset orange" to ("Sunset Orange" to Color(0xFFFF5E3A)),
        "tangerine" to ("Tangerine" to Color(0xFFEA580C)),
        "burnt orange" to ("Burnt Orange" to Color(0xFFC2410C)),
        "peach" to ("Peach" to Color(0xFFFB923C)),
        "apricot" to ("Apricot" to Color(0xFFFDBA74)),
        "amber" to ("Amber" to Color(0xFFF59E0B)),
        "gold" to ("Gold" to Color(0xFFEAB308)),
        "golden" to ("Gold" to Color(0xFFEAB308)),
        "yellow" to ("Yellow" to Color(0xFFEAB308)),
        "lemon" to ("Lemon" to Color(0xFFFACC15)),
        "sunflower" to ("Sunflower" to Color(0xFFF59E0B)),
        "mustard" to ("Mustard" to Color(0xFFCA8A04)),
        "honey" to ("Honey" to Color(0xFFD97706)),
        "cream" to ("Cream" to Color(0xFFFDE68A)),
        "sand" to ("Sand" to Color(0xFFD6B98C)),

        // Purples & Violets
        "purple" to ("Purple" to Color(0xFF9333EA)),
        "violet" to ("Violet" to Color(0xFF8B5CF6)),
        "indigo" to ("Indigo" to Color(0xFF6366F1)),
        "lavender" to ("Lavender" to Color(0xFFA78BFA)),
        "lilac" to ("Lilac" to Color(0xFFC084FC)),
        "orchid" to ("Orchid" to Color(0xFFD946EF)),
        "plum" to ("Plum" to Color(0xFF7E22CE)),
        "grape" to ("Grape" to Color(0xFF6D28D9)),
        "amethyst" to ("Amethyst" to Color(0xFF9333EA)),
        "mauve" to ("Mauve" to Color(0xFFA855F7)),
        "dark purple" to ("Dark Purple" to Color(0xFF581C87)),
        "deep purple" to ("Deep Purple" to Color(0xFF6D28D9)),

        // Neutrals & Earth Tones
        "brown" to ("Brown" to Color(0xFF92400E)),
        "chocolate" to ("Chocolate" to Color(0xFF78350F)),
        "coffee" to ("Coffee" to Color(0xFF6F4E37)),
        "mocha" to ("Mocha" to Color(0xFF8B5E3C)),
        "copper" to ("Copper" to Color(0xFFB45309)),
        "bronze" to ("Bronze" to Color(0xFFA16207)),
        "terracotta" to ("Terracotta" to Color(0xFFC25E3E)),
        "beige" to ("Beige" to Color(0xFFD2B48C)),
        "tan" to ("Tan" to Color(0xFFC8A27A)),
        "slate" to ("Slate" to Color(0xFF64748B)),
        "gray" to ("Gray" to Color(0xFF6B7280)),
        "grey" to ("Grey" to Color(0xFF6B7280)),
        "silver" to ("Silver" to Color(0xFF94A3B8)),
        "charcoal" to ("Charcoal" to Color(0xFF334155)),
        "graphite" to ("Graphite" to Color(0xFF475569)),
        "black" to ("Black" to Color(0xFF1E293B)),
        "obsidian" to ("Obsidian" to Color(0xFF1E293B)),
        "white" to ("White" to Color(0xFFE2E8F0)),
        "ivory" to ("Ivory" to Color(0xFFF1F5F9)),
        "pearl" to ("Pearl" to Color(0xFFCBD5E1))
    )

    fun resolve(input: String, fallback: Color = DefaultPrimary): ResolvedColor {
        val cleaned = input.trim().lowercase().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) {
            return ResolvedColor("Cobalt", fallback, false)
        }

        // 1. Direct hex support (#RRGGBB or RRGGBB)
        val hexCandidate = cleaned.removePrefix("#")
        if (hexCandidate.matches(Regex("^[0-9a-f]{6}$"))) {
            val parsed = hexCandidate.toLongOrNull(16)
            if (parsed != null) {
                return ResolvedColor(
                    canonicalName = "#${hexCandidate.uppercase()}",
                    color = Color(0xFF000000L or parsed),
                    exactMatch = true
                )
            }
        }

        // 2. Exact match
        namedColors[cleaned]?.let { (label, color) ->
            return ResolvedColor(label, color, true)
        }

        // 3. Space-removed match (e.g., "skyblue" -> "sky blue")
        val squashed = cleaned.replace(" ", "")
        namedColors.entries.firstOrNull { it.key.replace(" ", "") == squashed }?.let { (_, pair) ->
            return ResolvedColor(pair.first, pair.second, true)
        }

        // 4. Starts-with or contains match (e.g., "emer" -> "Emerald", "deep coral" -> "Coral")
        namedColors.entries.firstOrNull { it.key.startsWith(cleaned) }?.let { (_, pair) ->
            return ResolvedColor(pair.first, pair.second, true)
        }
        namedColors.entries.firstOrNull { cleaned.contains(it.key) || it.key.contains(cleaned) }?.let { (_, pair) ->
            return ResolvedColor(pair.first, pair.second, true)
        }

        // 5. Fallback
        return ResolvedColor(
            canonicalName = input.trim().replaceFirstChar { it.uppercase() },
            color = fallback,
            exactMatch = false
        )
    }

    fun onColorFor(background: Color): Color {
        return if (background.luminance() > 0.45f) Color(0xFF0B1120) else Color(0xFFFFFFFF)
    }

    fun matchingNames(query: String, limit: Int = 8): List<Pair<String, Color>> {
        val cleaned = query.trim().lowercase()
        if (cleaned.isEmpty()) {
            return quickSuggestions.take(limit).map { name ->
                val resolved = resolve(name)
                resolved.canonicalName to resolved.color
            }
        }
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<Pair<String, Color>>()
        for ((key, pair) in namedColors) {
            if (key.contains(cleaned) || pair.first.lowercase().contains(cleaned)) {
                if (seen.add(pair.first)) {
                    results.add(pair)
                    if (results.size >= limit) break
                }
            }
        }
        return results
    }
}
