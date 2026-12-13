package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

enum class IngredientUnit(val label: String, val defaultGrams: Double) {
    GRAM("g", 1.0),
    KILOGRAM("kg", 1000.0),
    MILLILITER("ml", 1.0),
    LITER("l", 1000.0),
    TBSP("EL", 15.0),
    TSP("TL", 5.0),
    PIECE("Stück", 100.0),
    CAN("Dose", 400.0),
    PACK("Packung", 250.0),
    CUP("Tasse", 240.0),
    SLICE("Scheibe", 35.0),
    CLOVE("Zehe", 5.0),
    BUNCH("Bund", 40.0),
    PINCH("Prise", 1.0);

    companion object {
        fun fromLabel(raw: String?): IngredientUnit =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) || it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: GRAM
    }
}

data class FoodNutritionEntry(
    val name: String,
    val aliases: List<String>,
    val category: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double = 0.0,
    val gramsPerPiece: Double = 100.0
)

data class RecipeIngredient(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val amount: Double,
    val unit: IngredientUnit = IngredientUnit.GRAM,
    val customKcal100: Double? = null,
    val customProtein100: Double? = null,
    val customCarbs100: Double? = null,
    val customFat100: Double? = null,
    val customFiber100: Double? = null
)

data class NutritionTotals(
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0
) {
    operator fun plus(other: NutritionTotals) = NutritionTotals(
        kcal = kcal + other.kcal,
        proteinG = proteinG + other.proteinG,
        carbsG = carbsG + other.carbsG,
        fatG = fatG + other.fatG,
        fiberG = fiberG + other.fiberG
    )

    operator fun times(factor: Double) = NutritionTotals(
        kcal = kcal * factor,
        proteinG = proteinG * factor,
        carbsG = carbsG * factor,
        fatG = fatG * factor,
        fiberG = fiberG * factor
    )

    operator fun div(divisor: Double): NutritionTotals {
        val d = divisor.coerceAtLeast(0.0001)
        return NutritionTotals(kcal / d, proteinG / d, carbsG / d, fatG / d, fiberG / d)
    }
}

data class IngredientNutritionBreakdown(
    val ingredient: RecipeIngredient,
    val scaledAmount: Double,
    val estimatedGrams: Double,
    val matchedFoodName: String?,
    val totals: NutritionTotals
)

data class StepTimerHint(
    val stepIndex: Int,
    val label: String,
    val durationSeconds: Long
)

data class RecipeDocument(
    val id: String = UUID.randomUUID().toString().take(10),
    val title: String = "Mein Lieblingsrezept",
    val category: String = "Hauptgericht",
    val imageUriString: String = "",
    val imageWorkspaceRelPath: String = "",
    val baseServings: Int = 2,
    val targetPersons: Int = 2,
    val prepDays: Int = 3,
    val mealsPerDay: Int = 1,
    val shelfLifeDays: Int = 4,
    val freezable: Boolean = true,
    val prepMinutes: Int = 15,
    val cookMinutes: Int = 25,
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val mdFilePath: String = "",
    val htmlFilePath: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class RecipeCalculationSummary(
    val totalPortions: Int,
    val scaleFactor: Double,
    val perPortion: NutritionTotals,
    val perPersonDay: NutritionTotals,
    val totalBatch: NutritionTotals,
    val macroProteinPct: Int,
    val macroCarbsPct: Int,
    val macroFatPct: Int,
    val matchedIngredientCount: Int,
    val unmatchedIngredientCount: Int,
    val breakdowns: List<IngredientNutritionBreakdown>,
    val stepTimerHints: List<StepTimerHint>,
    val prepCoverageDays: Int,
    val exceedsShelfLife: Boolean
)

data class WeeklyPrepSlot(
    val dayIndex: Int, // 0 = Mo .. 6 = So
    val mealSlot: String, // "Frühstück", "Mittag", "Abend"
    val recipeId: String,
    val recipeTitle: String,
    val persons: Int = 1
)

data class WeeklyFoodPrepPlan(
    val slots: List<WeeklyPrepSlot> = emptyList(),
    val dailyTargetKcal: Int = 2200,
    val dailyTargetProteinG: Int = 130
)

/**
 * 100% Offline German Recipe Nutrition Calculator, Portion & Food-Prep Week Planner,
 * and Dual `.md` + `.html` Web-Canvas Serializer.
 */
object RecipeNutritionEngine {

    private const val MD_JSON_START = "<!-- swipedeck-recipe-json:"
    private const val MD_JSON_END = "-->"

    val WEEK_DAYS_SHORT = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    val MEAL_SLOTS = listOf("Frühstück", "Mittag", "Abend")

    fun recipesDir(workspaceRoot: File): File =
        File(workspaceRoot, "Rezepte").apply { mkdirs() }

    private fun weeklyPlanFile(workspaceRoot: File): File =
        File(recipesDir(workspaceRoot), "_foodprep_wochenplan.json")

    // =========================================================================
    // OFFLINE GERMAN FOOD NUTRITION DATABASE (per 100 g)
    // =========================================================================

    val foodDatabase: List<FoodNutritionEntry> = listOf(
        // Proteine: Fleisch, Fisch, Eier, Pflanzlich
        FoodNutritionEntry("Hähnchenbrust", listOf("hähnchen", "hühnchen", "hühnerbrust", "chicken", "geflügel"), "Protein", 110.0, 23.0, 0.0, 1.5, 0.0, 160.0),
        FoodNutritionEntry("Putenbrust", listOf("pute", "putenfleisch", "putenschnitzel"), "Protein", 107.0, 24.0, 0.0, 1.0, 0.0, 160.0),
        FoodNutritionEntry("Rinderhackfleisch", listOf("hackfleisch", "rinderhack", "hack", "faschiertes"), "Protein", 215.0, 20.0, 0.0, 15.0, 0.0, 100.0),
        FoodNutritionEntry("Rinderhack mager", listOf("tatar", "mageres hack", "rindfleisch", "rindersteak", "steak"), "Protein", 142.0, 22.0, 0.0, 6.0, 0.0, 180.0),
        FoodNutritionEntry("Schweinefilet", listOf("schweinefleisch", "schwein", "schnitzel"), "Protein", 122.0, 22.0, 0.0, 3.5, 0.0, 150.0),
        FoodNutritionEntry("Speck / Bacon", listOf("bacon", "speck", "schinkenwürfel", "bauchspeck"), "Protein", 390.0, 14.0, 1.0, 36.0, 0.0, 20.0),
        FoodNutritionEntry("Kochschinken", listOf("schinken", "putenschinken", "hinterschinken"), "Protein", 108.0, 19.0, 1.0, 3.0, 0.0, 30.0),
        FoodNutritionEntry("Lachs", listOf("lachsfilet", "räucherlachs", "salmon"), "Fisch", 208.0, 20.0, 0.0, 13.0, 0.0, 150.0),
        FoodNutritionEntry("Thunfisch (eigenem Saft)", listOf("thunfisch", "tuna"), "Fisch", 112.0, 25.5, 0.0, 1.0, 0.0, 150.0),
        FoodNutritionEntry("Garnelen", listOf("shrimps", "scampi", "krabben"), "Fisch", 85.0, 18.5, 0.5, 1.0, 0.0, 15.0),
        FoodNutritionEntry("Kabeljau / Weißfisch", listOf("kabeljau", "seelachs", "fisch", "forelle", "fischfilet"), "Fisch", 82.0, 18.0, 0.0, 0.7, 0.0, 150.0),
        FoodNutritionEntry("Ei", listOf("eier", "hühnerei", "vollei"), "Protein", 143.0, 12.6, 0.7, 9.5, 0.0, 60.0),
        FoodNutritionEntry("Tofu", listOf("räuchertofu", "seidentofu", "tofu natur"), "Protein", 125.0, 13.5, 2.0, 7.0, 1.2, 200.0),
        FoodNutritionEntry("Tempeh", listOf("soja tempeh"), "Protein", 192.0, 19.0, 8.0, 10.5, 5.0, 100.0),
        FoodNutritionEntry("Seitan", listOf("weizeneiweiß"), "Protein", 145.0, 25.0, 4.0, 2.0, 0.5, 100.0),
        FoodNutritionEntry("Proteinpulver (Whey)", listOf("whey", "proteinpulver", "eiweißpulver"), "Protein", 385.0, 78.0, 6.0, 5.0, 1.0, 30.0),

        // Getreide, Nudeln, Reis, Hülsenfrüchte
        FoodNutritionEntry("Nudeln (trocken)", listOf("pasta", "spaghetti", "penne", "fusilli", "tagliatelle", "macaroni", "nudeln"), "Getreide", 358.0, 12.5, 71.0, 1.8, 3.0, 100.0),
        FoodNutritionEntry("Vollkornnudeln (trocken)", listOf("vollkornpasta", "vollkornspaghetti", "dinkelnudeln"), "Getreide", 345.0, 13.5, 65.0, 2.5, 8.0, 100.0),
        FoodNutritionEntry("Reis (trocken)", listOf("basmatireis", "jasminreis", "langkornreis", "risottoreis", "reis"), "Getreide", 355.0, 7.5, 78.0, 0.8, 1.4, 100.0),
        FoodNutritionEntry("Vollkornreis (trocken)", listOf("naturreis", "brauner reis"), "Getreide", 352.0, 8.0, 72.0, 2.7, 3.5, 100.0),
        FoodNutritionEntry("Haferflocken", listOf("hafer", "oats", "porridge", "zarte haferflocken"), "Getreide", 372.0, 13.5, 58.7, 7.0, 10.0, 50.0),
        FoodNutritionEntry("Quinoa (trocken)", listOf("quinoa"), "Getreide", 368.0, 14.1, 64.2, 6.1, 7.0, 100.0),
        FoodNutritionEntry("Couscous (trocken)", listOf("couscous"), "Getreide", 356.0, 12.8, 72.0, 0.6, 5.0, 100.0),
        FoodNutritionEntry("Bulgur (trocken)", listOf("bulgur"), "Getreide", 342.0, 12.3, 69.0, 1.3, 12.5, 100.0),
        FoodNutritionEntry("Kartoffeln", listOf("kartoffel", "festkochende kartoffeln", "mehligkochende kartoffeln"), "Gemüse", 77.0, 2.0, 15.5, 0.1, 2.1, 100.0),
        FoodNutritionEntry("Süßkartoffel", listOf("süßkartoffeln", "sweet potato"), "Gemüse", 86.0, 1.6, 20.0, 0.1, 3.0, 220.0),
        FoodNutritionEntry("Gnocchi", listOf("kartoffelgnocchi"), "Getreide", 160.0, 4.0, 33.0, 0.8, 1.8, 100.0),
        FoodNutritionEntry("Weizenmehl", listOf("mehl", "dinkelmehl", "typenmehl"), "Getreide", 348.0, 10.5, 72.0, 1.1, 3.5, 100.0),
        FoodNutritionEntry("Vollkornmehl", listOf("weizenvollkornmehl", "dinkelvollkornmehl"), "Getreide", 332.0, 12.5, 61.0, 2.2, 11.0, 100.0),
        FoodNutritionEntry("Vollkornbrot", listOf("brot", "roggenbrot", "bauernbrot", "sauerteigbrot"), "Getreide", 225.0, 7.8, 41.0, 1.8, 7.5, 50.0),
        FoodNutritionEntry("Toastbrot", listOf("toast", "weißbrot", "baguette", "brötchen", "ciabatta"), "Getreide", 265.0, 8.5, 49.0, 3.2, 3.0, 30.0),
        FoodNutritionEntry("Tortilla Wrap", listOf("wrap", "wraps", "tortilla"), "Getreide", 305.0, 8.2, 51.0, 7.2, 3.2, 62.0),
        FoodNutritionEntry("Linsen (trocken)", listOf("rote linsen", "belugalinsen", "berg-linsen", "linsen"), "Hülsenfrüchte", 335.0, 24.5, 52.0, 1.5, 11.0, 100.0),
        FoodNutritionEntry("Kichererbsen (gekocht/Dose)", listOf("kichererbsen", "chickpeas"), "Hülsenfrüchte", 130.0, 7.0, 17.5, 2.2, 6.0, 240.0),
        FoodNutritionEntry("Kidneybohnen (Dose)", listOf("kidneybohnen", "bohnen", "schwarze bohnen", "weiße bohnen"), "Hülsenfrüchte", 108.0, 7.5, 14.5, 0.6, 6.8, 250.0),
        FoodNutritionEntry("Erbsen", listOf("tiefkühlerbsen", "grüne erbsen"), "Hülsenfrüchte", 81.0, 5.4, 12.5, 0.4, 5.1, 100.0),
        FoodNutritionEntry("Mais (Dose)", listOf("zuckermais", "mais"), "Gemüse", 86.0, 3.2, 16.0, 1.2, 2.5, 140.0),

        // Gemüse & Kräuter
        FoodNutritionEntry("Tomaten", listOf("tomate", "cherrytomaten", "kirschtomaten", "rispentomaten"), "Gemüse", 18.0, 0.9, 2.6, 0.2, 1.2, 110.0),
        FoodNutritionEntry("Passierte Tomaten", listOf("stückige tomaten", "dosentomaten", "gehackte tomaten", "tomatensauce", "passata"), "Gemüse", 30.0, 1.4, 4.8, 0.3, 1.5, 400.0),
        FoodNutritionEntry("Tomatenmark", listOf("tomatenpaste"), "Gemüse", 88.0, 4.3, 15.0, 0.5, 4.1, 20.0),
        FoodNutritionEntry("Zwiebel", listOf("zwiebeln", "rote zwiebel", "schalotte", "frühlingszwiebel"), "Gemüse", 40.0, 1.1, 7.5, 0.1, 1.7, 90.0),
        FoodNutritionEntry("Knoblauch", listOf("knoblauchzehe", "knoblauchzehen"), "Gemüse", 142.0, 6.1, 28.0, 0.5, 2.1, 5.0),
        FoodNutritionEntry("Paprika", listOf("rote paprika", "gelbe paprika", "grüne paprika", "spitzpaprika"), "Gemüse", 31.0, 1.0, 5.8, 0.3, 2.1, 160.0),
        FoodNutritionEntry("Brokkoli", listOf("broccoli"), "Gemüse", 34.0, 2.8, 4.0, 0.4, 2.6, 350.0),
        FoodNutritionEntry("Blumenkohl", listOf("karfiol"), "Gemüse", 25.0, 2.0, 3.0, 0.3, 2.0, 500.0),
        FoodNutritionEntry("Spinat", listOf("babyspinat", "blattspinat"), "Gemüse", 23.0, 2.9, 1.4, 0.4, 2.2, 100.0),
        FoodNutritionEntry("Karotten", listOf("möhre", "möhren", "karotte", "wurzel"), "Gemüse", 39.0, 0.9, 6.8, 0.2, 2.8, 80.0),
        FoodNutritionEntry("Zucchini", listOf("zucchetti"), "Gemüse", 19.0, 1.2, 2.2, 0.3, 1.0, 220.0),
        FoodNutritionEntry("Aubergine", listOf("auberginen", "melanzani"), "Gemüse", 25.0, 1.0, 3.0, 0.2, 3.0, 300.0),
        FoodNutritionEntry("Gurke", listOf("salatgurke", "schlangengurke", "minigurke"), "Gemüse", 14.0, 0.6, 2.2, 0.2, 0.6, 350.0),
        FoodNutritionEntry("Champignons", listOf("pilze", "braune champignons", "kräuterseitlinge", "pfifferlinge"), "Gemüse", 22.0, 3.1, 0.6, 0.3, 1.5, 25.0),
        FoodNutritionEntry("Avocado", listOf("avocados"), "Gemüse", 160.0, 2.0, 2.0, 15.0, 6.7, 160.0),
        FoodNutritionEntry("Kürbis (Hokkaido)", listOf("kürbis", "hokkaido", "butternut"), "Gemüse", 62.0, 1.7, 12.0, 0.5, 2.4, 800.0),
        FoodNutritionEntry("Lauch / Porree", listOf("lauch", "porree"), "Gemüse", 31.0, 1.5, 5.0, 0.3, 2.3, 200.0),
        FoodNutritionEntry("Weißkohl / Rotkohl", listOf("kohl", "weißkohl", "rotkohl", "spitzkohl", "wirsing"), "Gemüse", 28.0, 1.4, 4.2, 0.2, 2.6, 400.0),
        FoodNutritionEntry("Grüner Salat", listOf("salat", "feldsalat", "rucola", "eisbergsalat", "romana"), "Gemüse", 16.0, 1.4, 1.6, 0.2, 1.5, 100.0),
        FoodNutritionEntry("Sellerie", listOf("staudensellerie", "knollensellerie"), "Gemüse", 19.0, 1.1, 2.2, 0.2, 1.8, 60.0),
        FoodNutritionEntry("Ingwer", listOf("ingwerwurzel"), "Gemüse", 80.0, 1.8, 15.8, 0.8, 2.0, 25.0),
        FoodNutritionEntry("Frische Kräuter", listOf("petersilie", "basilikum", "schnittlauch", "koriander", "dill", "rosmarin", "thymian"), "Kräuter", 35.0, 3.0, 4.0, 0.6, 3.0, 25.0),

        // Obst
        FoodNutritionEntry("Apfel", listOf("äpfel"), "Obst", 52.0, 0.3, 11.4, 0.2, 2.4, 160.0),
        FoodNutritionEntry("Banane", listOf("bananen"), "Obst", 89.0, 1.1, 20.0, 0.3, 2.6, 120.0),
        FoodNutritionEntry("Beerenmix", listOf("beeren", "himbeeren", "blaubeeren", "heidelbeeren", "brombeeren"), "Obst", 48.0, 1.0, 9.0, 0.4, 4.5, 100.0),
        FoodNutritionEntry("Erdbeeren", listOf("erdbeere"), "Obst", 32.0, 0.7, 5.5, 0.3, 2.0, 15.0),
        FoodNutritionEntry("Zitrone / Zitronensaft", listOf("zitrone", "zitronensaft", "limette", "limettensaft"), "Obst", 29.0, 0.7, 5.4, 0.3, 1.0, 70.0),
        FoodNutritionEntry("Orange", listOf("orangen", "orangensaft", "mandarine"), "Obst", 47.0, 0.9, 9.4, 0.1, 2.2, 180.0),
        FoodNutritionEntry("Mango", listOf("mangos"), "Obst", 60.0, 0.8, 13.4, 0.4, 1.6, 250.0),
        FoodNutritionEntry("Datteln", listOf("dattel", "medjool"), "Obst", 282.0, 2.4, 67.0, 0.4, 8.0, 20.0),

        // Milchprodukte & Käse & Pflanzendrinks
        FoodNutritionEntry("Milch (1,5%)", listOf("milch", "fettarme milch", "vollmilch", "kuhmilch"), "Milchprodukt", 47.0, 3.4, 4.8, 1.5, 0.0, 250.0),
        FoodNutritionEntry("Hafermilch", listOf("haferdrink", "oat milk"), "Milchprodukt", 44.0, 1.0, 6.8, 1.4, 0.8, 250.0),
        FoodNutritionEntry("Mandelmilch", listOf("mandeldrink", "sojamilch", "sojadrink"), "Milchprodukt", 24.0, 1.0, 1.2, 1.5, 0.4, 250.0),
        FoodNutritionEntry("Magerquark", listOf("quark", "speisequark", "topfen"), "Milchprodukt", 67.0, 12.0, 4.0, 0.3, 0.0, 250.0),
        FoodNutritionEntry("Skyr", listOf("skyr natur"), "Milchprodukt", 63.0, 11.0, 4.0, 0.2, 0.0, 150.0),
        FoodNutritionEntry("Joghurt (3,5%)", listOf("joghurt", "naturjoghurt"), "Milchprodukt", 63.0, 3.5, 4.5, 3.5, 0.0, 150.0),
        FoodNutritionEntry("Griechischer Joghurt", listOf("griechischer joghurt", "sahnejoghurt"), "Milchprodukt", 118.0, 5.5, 4.0, 9.0, 0.0, 150.0),
        FoodNutritionEntry("Sahne (Schlagsahne)", listOf("sahne", "kochsahne", "schlagsahne", "obers"), "Milchprodukt", 292.0, 2.5, 3.2, 30.0, 0.0, 200.0),
        FoodNutritionEntry("Schmand / Crème fraîche", listOf("schmand", "creme fraiche", "crème fraîche", "saure sahne", "sauerrahm"), "Milchprodukt", 240.0, 2.7, 3.2, 24.0, 0.0, 200.0),
        FoodNutritionEntry("Frischkäse", listOf("philadelphia", "frischkäse natur", "kräuterfrischkäse"), "Milchprodukt", 235.0, 5.8, 3.5, 22.0, 0.0, 175.0),
        FoodNutritionEntry("Butter", listOf("kräuterbutter", "margarine"), "Fett", 741.0, 0.7, 0.6, 82.0, 0.0, 10.0),
        FoodNutritionEntry("Mozzarella", listOf("büffelmozzarella", "mozzarella light"), "Käse", 254.0, 18.5, 1.5, 19.5, 0.0, 125.0),
        FoodNutritionEntry("Parmesan", listOf("parmigiano", "grana padano", "hartkäse"), "Käse", 392.0, 35.0, 0.5, 28.0, 0.0, 20.0),
        FoodNutritionEntry("Gouda / Reibekäse", listOf("käse", "gouda", "emmental", "emmentaler", "cheddar", "reibekäse", "gratinkäse"), "Käse", 356.0, 25.0, 0.5, 28.0, 0.0, 30.0),
        FoodNutritionEntry("Feta / Hirtenkäse", listOf("feta", "schafskäse", "hirtenkäse"), "Käse", 264.0, 15.0, 1.0, 22.0, 0.0, 150.0),
        FoodNutritionEntry("Ricotta / Hüttenkäse", listOf("ricotta", "hüttenkäse", "körniger frischkäse"), "Käse", 104.0, 12.5, 2.8, 4.5, 0.0, 200.0),

        // Öle, Nüsse, Samen, Saucen & Backzutaten
        FoodNutritionEntry("Olivenöl", listOf("öl", "rapsöl", "sonnenblumenöl", "kokosöl", "sesamöl", "bratöl", "pflanzenöl"), "Fett", 884.0, 0.0, 0.0, 100.0, 0.0, 14.0),
        FoodNutritionEntry("Kokosmilch", listOf("kokossahne"), "Fett", 190.0, 2.0, 3.5, 19.0, 0.5, 400.0),
        FoodNutritionEntry("Pesto", listOf("pesto verde", "pesto rosso", "basilikumpesto"), "Sauce", 420.0, 5.0, 6.0, 42.0, 2.0, 20.0),
        FoodNutritionEntry("Sojasauce", listOf("sojasoße", "tamari", "teriyaki"), "Sauce", 60.0, 8.0, 6.0, 0.1, 0.5, 15.0),
        FoodNutritionEntry("Mandeln", listOf("mandel", "mandelblättchen", "gemahlene mandeln"), "Nüsse", 585.0, 21.0, 9.0, 50.0, 12.0, 30.0),
        FoodNutritionEntry("Walnüsse", listOf("walnuss", "pekannüsse", "haselnüsse"), "Nüsse", 654.0, 15.2, 7.0, 65.0, 6.7, 30.0),
        FoodNutritionEntry("Cashews", listOf("cashewkerne", "pinienkerne", "erdnüsse"), "Nüsse", 572.0, 18.0, 27.0, 44.0, 3.3, 30.0),
        FoodNutritionEntry("Erdnussbutter", listOf("erdnussmus", "mandelmus", "tahini", "sesammus"), "Nüsse", 598.0, 25.0, 14.0, 50.0, 8.0, 20.0),
        FoodNutritionEntry("Chiasamen / Leinsamen", listOf("chiasamen", "leinsamen", "sesam", "kürbiskerne", "sonnenblumenkerne"), "Nüsse", 510.0, 19.0, 12.0, 36.0, 24.0, 15.0),
        FoodNutritionEntry("Honig", listOf("ahornsirup", "agavendicksaft", "sirup"), "Süß", 304.0, 0.3, 76.0, 0.0, 0.0, 20.0),
        FoodNutritionEntry("Zucker", listOf("brauner zucker", "puderzucker", "rohrzucker", "vanillezucker"), "Süß", 400.0, 0.0, 100.0, 0.0, 0.0, 12.0),
        FoodNutritionEntry("Zartbitterschokolade", listOf("schokolade", "dunkle schokolade", "schokodrops", "kakao", "backkakao"), "Süß", 535.0, 7.5, 46.0, 35.0, 8.0, 25.0),
        FoodNutritionEntry("Gemüsebrühe", listOf("brühe", "hühnerbrühe", "rinderbrühe", "fond"), "Gewürz", 8.0, 0.4, 1.0, 0.2, 0.0, 250.0),
        FoodNutritionEntry("Essig / Balsamico", listOf("essig", "balsamico", "apfelessig"), "Gewürz", 35.0, 0.2, 6.5, 0.0, 0.0, 15.0),
        FoodNutritionEntry("Senf", listOf("dijonsenf", "mittelscharfer senf"), "Gewürz", 110.0, 6.0, 6.0, 6.0, 3.0, 15.0),
        FoodNutritionEntry("Salz & Gewürze", listOf("salz", "pfeffer", "paprikapulver", "curry", "curcuma", "kurkuma", "kreuzkümmel", "oregano", "zimt", "muskat", "chili", "backpulver", "hefe", "wasser"), "Gewürz", 0.0, 0.0, 0.0, 0.0, 0.0, 3.0)
    )

    private fun normalizeQuery(raw: String): String =
        raw.lowercase(Locale.GERMAN)
            .replace(Regex("[^a-zäöüß0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun findNutritionForIngredient(name: String): FoodNutritionEntry? {
        val q = normalizeQuery(name)
        if (q.isBlank()) return null

        // 1. Exact name or alias match
        foodDatabase.firstOrNull { entry ->
            normalizeQuery(entry.name) == q || entry.aliases.any { normalizeQuery(it) == q }
        }?.let { return it }

        // 2. Longest alias/name contained inside ingredient name (e.g. "Bio Hähnchenbrustfilet" -> "hähnchenbrust")
        val allCandidates = foodDatabase.flatMap { entry ->
            (listOf(entry.name) + entry.aliases).map { key -> normalizeQuery(key) to entry }
        }.filter { it.first.length >= 2 }
            .sortedByDescending { it.first.length }

        allCandidates.firstOrNull { (key, _) -> q.contains(key) }?.let { return it.second }

        // 3. Reverse contains (user typed short stem like "hähnc" or "brok")
        allCandidates.firstOrNull { (key, _) -> q.length >= 3 && key.contains(q) }?.let { return it.second }

        return null
    }

    fun searchSuggestions(query: String, limit: Int = 8): List<FoodNutritionEntry> {
        val q = normalizeQuery(query)
        if (q.isBlank()) return foodDatabase.take(limit)
        return foodDatabase.filter { entry ->
            normalizeQuery(entry.name).contains(q) || entry.aliases.any { normalizeQuery(it).contains(q) }
        }.take(limit)
    }

    fun estimateGrams(ingredient: RecipeIngredient, matched: FoodNutritionEntry?): Double {
        val amt = ingredient.amount.coerceAtLeast(0.0)
        return when (ingredient.unit) {
            IngredientUnit.GRAM -> amt
            IngredientUnit.KILOGRAM -> amt * 1000.0
            IngredientUnit.MILLILITER -> amt
            IngredientUnit.LITER -> amt * 1000.0
            IngredientUnit.PIECE -> amt * (matched?.gramsPerPiece ?: ingredient.unit.defaultGrams)
            else -> amt * ingredient.unit.defaultGrams
        }
    }

    /**
     * Full live calculation of per-portion, per-day, and total Food-Prep batch nutrition,
     * macro percentages, scaled ingredient amounts, and automatic cooking step timers.
     */
    fun calculate(recipe: RecipeDocument): RecipeCalculationSummary {
        val base = recipe.baseServings.coerceAtLeast(1)
        val persons = recipe.targetPersons.coerceAtLeast(1)
        val prepDays = recipe.prepDays.coerceAtLeast(1)
        val mealsPerDay = recipe.mealsPerDay.coerceAtLeast(1)
        val totalPortions = persons * prepDays * mealsPerDay
        val scaleFactor = totalPortions.toDouble() / base.toDouble()

        var matchedCount = 0
        var unmatchedCount = 0
        val breakdowns = mutableListOf<IngredientNutritionBreakdown>()
        var batchTotals = NutritionTotals()

        for (ing in recipe.ingredients) {
            val matched = findNutritionForIngredient(ing.name)
            val scaledAmount = ing.amount * scaleFactor
            val scaledIng = ing.copy(amount = scaledAmount)
            val grams = estimateGrams(scaledIng, matched)
            val factor100 = grams / 100.0

            val hasCustom = ing.customKcal100 != null || ing.customProtein100 != null ||
                ing.customCarbs100 != null || ing.customFat100 != null
            val kcal100 = ing.customKcal100 ?: matched?.kcalPer100g ?: 0.0
            val prot100 = ing.customProtein100 ?: matched?.proteinPer100g ?: 0.0
            val carb100 = ing.customCarbs100 ?: matched?.carbsPer100g ?: 0.0
            val fat100 = ing.customFat100 ?: matched?.fatPer100g ?: 0.0
            val fib100 = ing.customFiber100 ?: matched?.fiberPer100g ?: 0.0

            if (matched != null || hasCustom) matchedCount++ else unmatchedCount++

            val t = NutritionTotals(
                kcal = kcal100 * factor100,
                proteinG = prot100 * factor100,
                carbsG = carb100 * factor100,
                fatG = fat100 * factor100,
                fiberG = fib100 * factor100
            )
            batchTotals += t
            breakdowns.add(
                IngredientNutritionBreakdown(
                    ingredient = ing,
                    scaledAmount = scaledAmount,
                    estimatedGrams = grams,
                    matchedFoodName = matched?.name ?: if (hasCustom) "Eigener Wert" else null,
                    totals = t
                )
            )
        }

        val perPortion = batchTotals / totalPortions.toDouble()
        val perPersonDay = perPortion * mealsPerDay.toDouble()

        val pKcal = perPortion.proteinG * 4.0
        val cKcal = perPortion.carbsG * 4.0
        val fKcal = perPortion.fatG * 9.0
        val macroSum = (pKcal + cKcal + fKcal).coerceAtLeast(0.001)
        val pPct = ((pKcal / macroSum) * 100.0).roundToInt()
        val cPct = ((cKcal / macroSum) * 100.0).roundToInt()
        val fPct = (100 - pPct - cPct).coerceAtLeast(0)

        val timers = recipe.steps.mapIndexedNotNull { idx, step ->
            val secs = extractTimerSecondsFromText(step) ?: return@mapIndexedNotNull null
            StepTimerHint(
                stepIndex = idx,
                label = "Schritt ${idx + 1}: ${step.take(28).trim()}",
                durationSeconds = secs
            )
        }

        return RecipeCalculationSummary(
            totalPortions = totalPortions,
            scaleFactor = scaleFactor,
            perPortion = perPortion,
            perPersonDay = perPersonDay,
            totalBatch = batchTotals,
            macroProteinPct = if (perPortion.kcal > 1.0) pPct else 0,
            macroCarbsPct = if (perPortion.kcal > 1.0) cPct else 0,
            macroFatPct = if (perPortion.kcal > 1.0) fPct else 0,
            matchedIngredientCount = matchedCount,
            unmatchedIngredientCount = unmatchedCount,
            breakdowns = breakdowns,
            stepTimerHints = timers,
            prepCoverageDays = prepDays,
            exceedsShelfLife = prepDays > recipe.shelfLifeDays
        )
    }

    /**
     * Extracts duration in seconds from German cooking instructions like "15 Min.", "1 Std 20 Min", "45 Sek".
     */
    fun extractTimerSecondsFromText(text: String): Long? {
        val lower = text.lowercase(Locale.GERMAN)
        val hourMatch = Regex("(\\d+)\\s*(std|stunde|stunden|h\\b)").find(lower)
        val minMatch = Regex("(\\d+)\\s*(min|minute|minuten|m\\b)").find(lower)
        val secMatch = Regex("(\\d+)\\s*(sek|sekunde|sekunden|s\\b)").find(lower)
        var total = 0L
        hourMatch?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { total += it * 3600L }
        minMatch?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { total += it * 60L }
        secMatch?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { total += it }
        return if (total in 5L..43_200L) total else null
    }

    fun formatAmount(value: Double): String {
        if (value <= 0.0) return "0"
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString()
        else String.format(Locale.GERMAN, "%.1f", rounded)
    }

    // =========================================================================
    // DUAL EXPORT: STANDARDIZED MARKDOWN (.md) & WEB-CANVAS (.html)
    // =========================================================================

    fun saveRecipeAsMarkdown(
        context: Context,
        workspaceRoot: File,
        recipe: RecipeDocument
    ): Result<File> = runCatching {
        val dir = recipesDir(workspaceRoot)
        val slug = WebCanvasEngine.slugify(recipe.title)
        val target = if (recipe.mdFilePath.isNotBlank()) {
            val candidate = File(recipe.mdFilePath)
            val rel = WebCanvasEngine.toWorkspaceRelativePath(workspaceRoot, candidate)
            if (rel != null) WebCanvasEngine.resolveSafeWorkspaceFile(workspaceRoot, rel) ?: File(dir, "$slug.md")
            else File(dir, "$slug.md")
        } else {
            File(dir, "$slug.md")
        }
        target.parentFile?.mkdirs()

        // Ensure recipe photo is inside workspace so the Markdown link is portable offline
        val (relImg, resolvedUri) = if (recipe.imageUriString.isNotBlank()) {
            WebCanvasEngine.ensureAssetInsideWorkspace(
                context, workspaceRoot, "rezept_${recipe.id}", recipe.imageUriString, "${slug}_bild.jpg"
            )
        } else "" to ""

        val finalRecipe = recipe.copy(
            imageWorkspaceRelPath = relImg.ifBlank { recipe.imageWorkspaceRelPath },
            imageUriString = resolvedUri.ifBlank { recipe.imageUriString },
            mdFilePath = target.absolutePath,
            updatedAt = System.currentTimeMillis()
        )
        val summary = calculate(finalRecipe)
        val md = buildMarkdownContent(finalRecipe, summary)
        target.writeText(md, Charsets.UTF_8)
        target
    }

    private fun buildMarkdownContent(recipe: RecipeDocument, summary: RecipeCalculationSummary): String {
        val sb = StringBuilder()
        sb.appendLine("# ${recipe.title}")
        sb.appendLine()
        if (recipe.imageWorkspaceRelPath.isNotBlank()) {
            val relFromRezepte = "../${recipe.imageWorkspaceRelPath}"
            sb.appendLine("![${recipe.title}]($relFromRezepte)")
            sb.appendLine()
        }
        sb.appendLine("**Kategorie:** ${recipe.category} · **Vorbereitung:** ${recipe.prepMinutes} Min · **Kochzeit:** ${recipe.cookMinutes} Min")
        sb.appendLine("**Personen:** ${recipe.targetPersons} · **Food-Prep:** ${recipe.prepDays} Tage (${summary.totalPortions} Portionen gesamt) · **Haltbar:** ${recipe.shelfLifeDays} Tage${if (recipe.freezable) " (einfrierbar)" else ""}")
        sb.appendLine()
        sb.appendLine("## Nährwerte (automatisch berechnet)")
        sb.appendLine("| Wert | Pro Portion | Pro Person/Tag | Gesamt (${summary.totalPortions} Port.) |")
        sb.appendLine("|---|---:|---:|---:|")
        sb.appendLine("| Kalorien | ${summary.perPortion.kcal.roundToInt()} kcal | ${summary.perPersonDay.kcal.roundToInt()} kcal | ${summary.totalBatch.kcal.roundToInt()} kcal |")
        sb.appendLine("| Eiweiß (Protein) | ${formatAmount(summary.perPortion.proteinG)} g | ${formatAmount(summary.perPersonDay.proteinG)} g | ${formatAmount(summary.totalBatch.proteinG)} g |")
        sb.appendLine("| Kohlenhydrate | ${formatAmount(summary.perPortion.carbsG)} g | ${formatAmount(summary.perPersonDay.carbsG)} g | ${formatAmount(summary.totalBatch.carbsG)} g |")
        sb.appendLine("| Fett | ${formatAmount(summary.perPortion.fatG)} g | ${formatAmount(summary.perPersonDay.fatG)} g | ${formatAmount(summary.totalBatch.fatG)} g |")
        sb.appendLine("| Ballaststoffe | ${formatAmount(summary.perPortion.fiberG)} g | ${formatAmount(summary.perPersonDay.fiberG)} g | ${formatAmount(summary.totalBatch.fiberG)} g |")
        sb.appendLine()
        sb.appendLine("## Zutaten (für ${recipe.targetPersons} Pers. × ${recipe.prepDays} Food-Prep-Tage = ${summary.totalPortions} Port.)")
        summary.breakdowns.forEach { b ->
            sb.appendLine("- **${formatAmount(b.scaledAmount)} ${b.ingredient.unit.label}** ${b.ingredient.name} _(${b.totals.kcal.roundToInt()} kcal · ${formatAmount(b.totals.proteinG)}g P)_")
        }
        sb.appendLine()
        sb.appendLine("## Zubereitung")
        recipe.steps.forEachIndexed { idx, step ->
            if (step.isNotBlank()) sb.appendLine("${idx + 1}. $step")
        }
        if (recipe.notes.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("## Notizen & Aufbewahrung")
            sb.appendLine(recipe.notes)
        }
        sb.appendLine()
        val safeJson = encodeRecipeToJson(recipe).replace("-->", "--\\u003E")
        sb.appendLine("$MD_JSON_START$safeJson$MD_JSON_END")
        return sb.toString()
    }

    fun parseRecipeFromMarkdown(workspaceRoot: File, mdFile: File): RecipeDocument? {
        if (!mdFile.isFile || mdFile.length() > 2_000_000L) return null
        val text = runCatching { mdFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val start = text.indexOf(MD_JSON_START)
        if (start < 0) return null
        val jsonStart = start + MD_JSON_START.length
        val end = text.indexOf(MD_JSON_END, jsonStart)
        if (end < 0) return null
        val jsonStr = text.substring(jsonStart, end).trim().replace("--\\u003E", "-->")
        return decodeRecipeFromJson(workspaceRoot, jsonStr, mdFile.absolutePath)
    }

    fun listSavedRecipeMarkdownFiles(workspaceRoot: File): List<File> {
        val results = mutableListOf<File>()
        runCatching {
            workspaceRoot.walkTopDown()
                .maxDepth(3)
                .onEnter { !it.name.startsWith(".") }
                .filter { it.isFile && it.extension.equals("md", ignoreCase = true) }
                .forEach { f ->
                    val hasMarker = runCatching {
                        f.length() <= 2_000_000L && f.readText(Charsets.UTF_8).contains(MD_JSON_START)
                    }.getOrDefault(false)
                    if (hasMarker) results.add(f)
                }
        }
        return results.sortedByDescending { it.lastModified() }
    }

    fun loadAllSavedRecipes(workspaceRoot: File): List<RecipeDocument> =
        listSavedRecipeMarkdownFiles(workspaceRoot).mapNotNull { parseRecipeFromMarkdown(workspaceRoot, it) }

    /**
     * Creates or appends structured, draggable & freely scalable Recipe Cards
     * (Hero Photo, Live Nutrition & Food-Prep Card, Scaled Ingredients Card, Steps Card)
     * directly onto a standardized Web-Canvas and writes the portable offline `.html` file!
     */
    fun buildWebCanvasFromRecipe(
        context: Context,
        workspaceRoot: File,
        recipe: RecipeDocument,
        existingCanvas: WebCanvasDocument? = null
    ): Pair<WebCanvasDocument, File?> {
        val summary = calculate(recipe)
        val slug = WebCanvasEngine.slugify(recipe.title)
        val baseCanvas = existingCanvas ?: WebCanvasDocument(
            id = "rezept_${recipe.id}",
            title = recipe.title,
            sourceLabel = "Kochrezept & Nährwert-Canvas",
            htmlFilePath = File(WebCanvasEngine.websitesDir(workspaceRoot), "$slug.html").absolutePath,
            themeId = WebCanvasTheme.RECIPE_PAPER.id,
            showGrid = true,
            blocks = emptyList()
        )
        val theme = baseCanvas.theme
        var cursorY = (baseCanvas.blocks.maxOfOrNull { it.yDp + it.heightDp } ?: 0f) + 16f
        var z = (baseCanvas.blocks.maxOfOrNull { it.zIndex } ?: 0) + 1
        val newBlocks = mutableListOf<WebCanvasBlock>()

        // 1. Optional Recipe Photo
        if (recipe.imageUriString.isNotBlank()) {
            val (relPath, resolvedUri) = WebCanvasEngine.ensureAssetInsideWorkspace(
                context, workspaceRoot, baseCanvas.id, recipe.imageUriString, "${slug}_foto.jpg"
            )
            newBlocks.add(
                WebCanvasBlock(
                    type = WebCanvasBlockType.IMAGE,
                    title = recipe.title,
                    workspaceRelativePath = relPath,
                    uriString = resolvedUri,
                    xDp = 16f,
                    yDp = cursorY,
                    widthDp = 328f,
                    heightDp = 210f,
                    zIndex = z++,
                    cardBgHex = theme.surfaceHex,
                    textColorHex = theme.textHex
                )
            )
            cursorY += 224f
        }

        // 2. Nutrition & Food-Prep Summary Card
        val nutritionBody = buildString {
            appendLine("Personen: ${recipe.targetPersons}  •  Food-Prep: ${recipe.prepDays} Tage (${summary.totalPortions} Portionen)")
            appendLine("Haltbarkeit: ${recipe.shelfLifeDays} Tage${if (recipe.freezable) " · Einfrierbar" else ""}")
            appendLine("- Pro Portion: ${summary.perPortion.kcal.roundToInt()} kcal | ${formatAmount(summary.perPortion.proteinG)}g Eiweiß | ${formatAmount(summary.perPortion.carbsG)}g KH | ${formatAmount(summary.perPortion.fatG)}g Fett | ${formatAmount(summary.perPortion.fiberG)}g Ballastst.")
            appendLine("- Makros: ${summary.macroProteinPct}% Protein · ${summary.macroCarbsPct}% KH · ${summary.macroFatPct}% Fett")
            append("- Gesamt-Batch: ${summary.totalBatch.kcal.roundToInt()} kcal (${formatAmount(summary.totalBatch.proteinG)}g Eiweiß)")
        }
        newBlocks.add(
            WebCanvasBlock(
                type = WebCanvasBlockType.TEXT,
                title = "${recipe.title} — Nährwerte & Food-Prep",
                textContent = nutritionBody,
                xDp = 16f,
                yDp = cursorY,
                widthDp = 328f,
                heightDp = 188f,
                zIndex = z++,
                cardBgHex = theme.surfaceHex,
                textColorHex = theme.textHex,
                fontSizeSp = 13.5f
            )
        )
        cursorY += 202f

        // 3. Scaled Ingredients Card
        val ingredientsBody = summary.breakdowns.joinToString("\n") { b ->
            "- ${formatAmount(b.scaledAmount)} ${b.ingredient.unit.label} ${b.ingredient.name} (${b.totals.kcal.roundToInt()} kcal)"
        }.ifBlank { "- Noch keine Zutaten eingetragen" }
        val ingHeight = (80f + summary.breakdowns.size * 22f).coerceIn(140f, 420f)
        newBlocks.add(
            WebCanvasBlock(
                type = WebCanvasBlockType.TEXT,
                title = "Zutaten (${summary.totalPortions} Portionen)",
                textContent = ingredientsBody,
                xDp = 16f,
                yDp = cursorY,
                widthDp = 328f,
                heightDp = ingHeight,
                zIndex = z++,
                cardBgHex = theme.surfaceHex,
                textColorHex = theme.textHex,
                fontSizeSp = 14f
            )
        )
        cursorY += ingHeight + 14f

        // 4. Steps Card
        val stepsBody = recipe.steps.filter { it.isNotBlank() }
            .mapIndexed { i, s -> "${i + 1}. $s" }
            .joinToString("\n\n")
            .ifBlank { "1. Zutaten vorbereiten und frisch genießen." }
        val stepsHeight = (88f + recipe.steps.size * 38f).coerceIn(150f, 460f)
        newBlocks.add(
            WebCanvasBlock(
                type = WebCanvasBlockType.TEXT,
                title = "Zubereitung (${recipe.prepMinutes + recipe.cookMinutes} Min.)",
                textContent = stepsBody,
                xDp = 16f,
                yDp = cursorY,
                widthDp = 328f,
                heightDp = stepsHeight,
                zIndex = z++,
                cardBgHex = theme.surfaceHex,
                textColorHex = theme.textHex,
                fontSizeSp = 14f
            )
        )
        cursorY += stepsHeight + 120f

        val finalCanvas = baseCanvas.copy(
            blocks = baseCanvas.blocks + newBlocks,
            canvasHeightDp = maxOf(baseCanvas.canvasHeightDp, cursorY),
            updatedAt = System.currentTimeMillis()
        )
        val savedHtml = WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, finalCanvas).getOrNull()
        val withPath = if (savedHtml != null) finalCanvas.copy(htmlFilePath = savedHtml.absolutePath) else finalCanvas
        return withPath to savedHtml
    }

    // =========================================================================
    // JSON CODEC (RECIPES & WEEKLY FOOD-PREP PLAN)
    // =========================================================================

    fun encodeRecipeToJson(r: RecipeDocument): String {
        val obj = JSONObject().apply {
            put("id", r.id)
            put("title", r.title)
            put("category", r.category)
            put("imageUriString", r.imageUriString)
            put("imageWorkspaceRelPath", r.imageWorkspaceRelPath)
            put("baseServings", r.baseServings)
            put("targetPersons", r.targetPersons)
            put("prepDays", r.prepDays)
            put("mealsPerDay", r.mealsPerDay)
            put("shelfLifeDays", r.shelfLifeDays)
            put("freezable", r.freezable)
            put("prepMinutes", r.prepMinutes)
            put("cookMinutes", r.cookMinutes)
            put("notes", r.notes)
            put("htmlFilePath", r.htmlFilePath)
            put("updatedAt", r.updatedAt)
            put("ingredients", JSONArray().apply {
                r.ingredients.forEach { ing ->
                    put(
                        JSONObject().apply {
                            put("id", ing.id)
                            put("name", ing.name)
                            put("amount", ing.amount)
                            put("unit", ing.unit.label)
                            ing.customKcal100?.let { put("customKcal100", it) }
                            ing.customProtein100?.let { put("customProtein100", it) }
                            ing.customCarbs100?.let { put("customCarbs100", it) }
                            ing.customFat100?.let { put("customFat100", it) }
                            ing.customFiber100?.let { put("customFiber100", it) }
                        }
                    )
                }
            })
            put("steps", JSONArray().apply { r.steps.forEach { put(it) } })
        }
        return obj.toString()
    }

    fun decodeRecipeFromJson(workspaceRoot: File, json: String, mdPath: String = ""): RecipeDocument? {
        return runCatching {
            val obj = JSONObject(json)
            val relImg = obj.optString("imageWorkspaceRelPath", "")
            val resolvedUri = if (relImg.isNotBlank()) {
                WebCanvasEngine.resolveSafeWorkspaceFile(workspaceRoot, relImg)
                    ?.takeIf { it.exists() }
                    ?.let { android.net.Uri.fromFile(it).toString() }
                    ?: obj.optString("imageUriString", "")
            } else obj.optString("imageUriString", "")

            val ingsArr = obj.optJSONArray("ingredients") ?: JSONArray()
            val ings = mutableListOf<RecipeIngredient>()
            for (i in 0 until ingsArr.length()) {
                val o = ingsArr.getJSONObject(i)
                ings.add(
                    RecipeIngredient(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        name = o.optString("name", ""),
                        amount = o.optDouble("amount", 0.0),
                        unit = IngredientUnit.fromLabel(o.optString("unit", "g")),
                        customKcal100 = if (o.has("customKcal100")) o.optDouble("customKcal100") else null,
                        customProtein100 = if (o.has("customProtein100")) o.optDouble("customProtein100") else null,
                        customCarbs100 = if (o.has("customCarbs100")) o.optDouble("customCarbs100") else null,
                        customFat100 = if (o.has("customFat100")) o.optDouble("customFat100") else null,
                        customFiber100 = if (o.has("customFiber100")) o.optDouble("customFiber100") else null
                    )
                )
            }
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val steps = (0 until stepsArr.length()).map { stepsArr.optString(it, "") }

            RecipeDocument(
                id = obj.optString("id", UUID.randomUUID().toString().take(10)),
                title = obj.optString("title", "Rezept"),
                category = obj.optString("category", "Hauptgericht"),
                imageUriString = resolvedUri,
                imageWorkspaceRelPath = relImg,
                baseServings = obj.optInt("baseServings", 2).coerceAtLeast(1),
                targetPersons = obj.optInt("targetPersons", 2).coerceAtLeast(1),
                prepDays = obj.optInt("prepDays", 3).coerceAtLeast(1),
                mealsPerDay = obj.optInt("mealsPerDay", 1).coerceAtLeast(1),
                shelfLifeDays = obj.optInt("shelfLifeDays", 4).coerceAtLeast(1),
                freezable = obj.optBoolean("freezable", true),
                prepMinutes = obj.optInt("prepMinutes", 15).coerceAtLeast(0),
                cookMinutes = obj.optInt("cookMinutes", 25).coerceAtLeast(0),
                ingredients = ings,
                steps = steps,
                notes = obj.optString("notes", ""),
                mdFilePath = mdPath,
                htmlFilePath = obj.optString("htmlFilePath", ""),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    fun saveWeeklyPrepPlan(workspaceRoot: File, plan: WeeklyFoodPrepPlan) {
        runCatching {
            val root = JSONObject().apply {
                put("dailyTargetKcal", plan.dailyTargetKcal)
                put("dailyTargetProteinG", plan.dailyTargetProteinG)
                put("slots", JSONArray().apply {
                    plan.slots.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("dayIndex", s.dayIndex)
                                put("mealSlot", s.mealSlot)
                                put("recipeId", s.recipeId)
                                put("recipeTitle", s.recipeTitle)
                                put("persons", s.persons)
                            }
                        )
                    }
                })
            }
            weeklyPlanFile(workspaceRoot).writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    fun loadWeeklyPrepPlan(workspaceRoot: File): WeeklyFoodPrepPlan {
        val file = weeklyPlanFile(workspaceRoot)
        if (!file.isFile) return WeeklyFoodPrepPlan()
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val arr = obj.optJSONArray("slots") ?: JSONArray()
            val slots = (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                WeeklyPrepSlot(
                    dayIndex = o.optInt("dayIndex", 0).coerceIn(0, 6),
                    mealSlot = o.optString("mealSlot", "Mittag"),
                    recipeId = o.optString("recipeId", ""),
                    recipeTitle = o.optString("recipeTitle", ""),
                    persons = o.optInt("persons", 1).coerceAtLeast(1)
                )
            }
            WeeklyFoodPrepPlan(
                slots = slots,
                dailyTargetKcal = obj.optInt("dailyTargetKcal", 2200).coerceIn(1000, 6000),
                dailyTargetProteinG = obj.optInt("dailyTargetProteinG", 130).coerceIn(30, 350)
            )
        }.getOrDefault(WeeklyFoodPrepPlan())
    }

    fun createStarterRecipe(): RecipeDocument = RecipeDocument(
        title = "High-Protein Hähnchen-Brokkoli-Reis Bowl",
        category = "Food-Prep",
        baseServings = 2,
        targetPersons = 2,
        prepDays = 3,
        mealsPerDay = 1,
        shelfLifeDays = 4,
        freezable = true,
        prepMinutes = 15,
        cookMinutes = 20,
        ingredients = listOf(
            RecipeIngredient(name = "Hähnchenbrust", amount = 350.0, unit = IngredientUnit.GRAM),
            RecipeIngredient(name = "Basmatireis", amount = 180.0, unit = IngredientUnit.GRAM),
            RecipeIngredient(name = "Brokkoli", amount = 300.0, unit = IngredientUnit.GRAM),
            RecipeIngredient(name = "Paprika", amount = 1.0, unit = IngredientUnit.PIECE),
            RecipeIngredient(name = "Olivenöl", amount = 1.5, unit = IngredientUnit.TBSP),
            RecipeIngredient(name = "Sojasauce", amount = 2.0, unit = IngredientUnit.TBSP),
            RecipeIngredient(name = "Knoblauch", amount = 2.0, unit = IngredientUnit.CLOVE)
        ),
        steps = listOf(
            "Reis gründlich waschen und in der doppelten Menge Salzwasser 12 Min. köcheln lassen.",
            "Hähnchenbrust würfeln und in Olivenöl mit Knoblauch 8 Min. goldbraun anbraten.",
            "Brokkoli und Paprika zugeben, mit Sojasauce ablöschen und weitere 6 Min. bissfest garen.",
            "Auf Meal-Prep-Boxen aufteilen, abkühlen lassen und luftdicht im Kühlschrank lagern."
        ),
        notes = "Hält sich im Kühlschrank 4 Tage frisch oder bis zu 2 Monate tiefgekühlt."
    )
}
