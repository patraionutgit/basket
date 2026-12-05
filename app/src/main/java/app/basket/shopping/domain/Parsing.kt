package app.basket.shopping.domain

/** What the user typed in the add field, split into a name and an optional quantity. */
data class ParsedInput(val name: String, val quantity: String)

private const val UNITS = "kg|g|gr|l|ml|buc|pcs|pc|bucati|pack|pachete|pachet|x"
private val LEADING = Regex("^(\\d+(?:[.,]\\d+)?\\s?(?:$UNITS)?)\\s+(.+)$", RegexOption.IGNORE_CASE)
private val LEADING_X = Regex("^(\\d+\\s?x)\\s*(.+)$", RegexOption.IGNORE_CASE)
private val TRAILING = Regex("^(.+?)\\s+(x\\s?\\d+|\\d+(?:[.,]\\d+)?\\s?(?:$UNITS))$", RegexOption.IGNORE_CASE)

/**
 * "2 milk" -> (milk, 2); "500g cheese" -> (cheese, 500g); "apples 1.5 kg" -> (apples, 1.5 kg);
 * "eggs x10" -> (eggs, x10). A bare trailing number stays in the name ("Omega 3").
 */
fun parseInput(raw: String): ParsedInput {
    val text = raw.trim().replace(Regex("\\s+"), " ")
    LEADING.matchEntire(text)?.let { return ParsedInput(it.groupValues[2].cap(), it.groupValues[1]) }
    LEADING_X.matchEntire(text)?.let { return ParsedInput(it.groupValues[2].cap(), it.groupValues[1]) }
    TRAILING.matchEntire(text)?.let { return ParsedInput(it.groupValues[1].cap(), it.groupValues[2]) }
    return ParsedInput(text.cap(), "")
}

private fun String.cap() = replaceFirstChar { it.uppercase() }

/**
 * Guesses the store section from the item's name, with English and Romanian keywords.
 * Sections are tried in an order that settles overlaps ("ice cream" is frozen, not dairy;
 * "tomato juice" is a drink, not produce).
 */
fun guessCategory(name: String): Category {
    val text = normalize(name)
    if (text.isEmpty()) return Category.OTHER
    val tokens = text.split(' ', '-', ',', '.')
    for ((category, keywords) in KEYWORDS) {
        for (kw in keywords) {
            val hit = when {
                ' ' in kw -> " $text ".contains(" $kw")
                kw.length < 4 -> tokens.any { it == kw }
                else -> tokens.any { it.startsWith(kw) }
            }
            if (hit) return category
        }
    }
    return Category.OTHER
}

private val KEYWORDS: List<Pair<Category, List<String>>> = listOf(
    Category.FROZEN to listOf(
        "frozen", "ice cream", "inghetat", "congelat", "pizza congelata", "cuburi de gheata", "ice cubes",
    ),
    Category.DRINKS to listOf(
        "water", "apa", "juice", "suc", "soda", "cola", "beer", "bere", "wine", "vin", "coffee", "cafea",
        "tea", "ceai", "lemonade", "limonada", "fanta", "sprite", "pepsi", "whisky", "vodka", "palinca",
        "tuica", "energy drink", "redbull", "red bull", "nectar", "kombucha", "sirop",
    ),
    Category.HOUSEHOLD to listOf(
        "detergent", "toilet paper", "hartie igienica", "paper towel", "prosoape de hartie", "servetel",
        "napkin", "trash bag", "saci menaj", "saci de gunoi", "bleach", "clor", "domestos", "sponge", "burete",
        "dish soap", "fairy", "lichid de vase", "balsam de rufe", "softener", "aluminium foil", "folie",
        "bec", "light bulb", "baterii", "batteries", "capsule", "tablete vase", "lavete", "mop",
        "odorizant", "insecticid", "chibrituri", "lumanari", "candles",
    ),
    Category.PERSONAL to listOf(
        "shampoo", "sampon", "soap", "sapun", "toothpaste", "pasta de dinti", "toothbrush", "periuta",
        "deodorant", "gel de dus", "shower gel", "razor", "aparat de ras", "lame", "spuma de ras", "crema de fata", "crema de maini", "face cream", "hand cream",
        "lotion", "cotton", "vata", "betisoare", "tampon", "absorbant", "scutece", "diapers", "wipes",
        "servetele umede", "balsam de par", "conditioner", "plasturi", "vitamin", "vitamine", "pastile",
        "medicament", "parfum",
    ),
    Category.PRODUCE to listOf(
        "apple", "mar", "mere", "banana", "orange", "portocal", "lemon", "lamai", "lamaie", "lime",
        "grape", "strugur", "pear", "pere", "para", "peach", "piersic", "plum", "prune", "cherr", "cires",
        "visin", "strawberr", "capsun", "blueberr", "afin", "raspberr", "zmeur", "melon", "pepene", "kiwi",
        "mango", "ananas", "pineapple", "avocado", "tomato", "rosii", "rosie", "potato", "cartof", "onion",
        "ceapa", "garlic", "usturoi", "carrot", "morcov", "cucumber", "castrave", "pepper", "ardei", "salad",
        "salata", "lettuce", "spinach", "spanac", "cabbage", "varza", "broccoli", "cauliflower", "conopida",
        "zucchini", "dovlecel", "eggplant", "vinete", "vanata", "mushroom", "ciuperc", "celery", "telina",
        "parsley", "patrunjel", "dill", "marar", "leurda", "ridich", "radish", "beet", "sfecla",
        "porumb", "pumpkin", "dovleac", "herbs", "verdeturi", "fruct", "fruit", "legum", "vegetable",
        "ginger", "ghimbir", "rucola", "arugula", "fasole verde", "mazare verde", "praz", "leek", "gutui",
        "rodie", "smochin", "caise", "apricot", "nectarin", "grapefruit", "mandarin", "clementin",
    ),
    Category.BAKERY to listOf(
        "bread", "paine", "chifl", "bun", "baguet", "bagheta", "croissant", "corn", "covrig", "pretzel",
        "lipie", "tortilla", "toast", "cozonac", "brioche", "foccacia", "focaccia", "pateu", "placint",
        "pie", "cake", "prajitur", "tort", "muffin", "donut", "gogos", "bagel", "biscuit", "pita",
    ),
    Category.MEAT to listOf(
        "chicken", "pui", "piept", "pulpe", "beef", "vita", "pork", "porc", "turkey", "curcan", "lamb",
        "miel", "meat", "carne", "mince", "tocat", "bacon", "sausage", "carnat", "carnati", "cremvursti",
        "parizer", "salam", "ham", "sunca", "prosciutto", "kaizer", "mici", "fish", "peste", "salmon",
        "somon", "tuna", "ton", "shrimp", "creveti", "cod", "macrou", "pastrav", "hering", "ficat",
        "snitel", "file", "cotlet", "ceafa", "costit", "pastrama", "rata", "duck",
    ),
    Category.DAIRY to listOf(
        "milk", "lapte", "cheese", "branza", "cascaval", "telemea", "mozzarella", "parmesan", "feta",
        "yogurt", "yoghurt", "iaurt", "butter", "unt", "cream", "smantana", "frisca", "kefir", "sana",
        "lapte batut", "egg", "eggs", "oua", "ou", "cottage", "urda", "mascarpone", "ricotta", "cas",
        "margarin", "budinca", "pudding", "desert lactat",
    ),
    Category.SNACKS to listOf(
        "chocolate", "ciocolat", "chips", "crackers", "covrigei", "pufuleti", "popcorn", "candy",
        "bomboane", "gum", "guma", "cookie", "napolitan", "wafer", "nuts", "nuci", "alune", "migdale",
        "almond", "peanut", "arahide", "seminte", "snack", "baton", "bar", "jeleuri", "halva", "rahat",
    ),
    Category.PANTRY to listOf(
        "rice", "orez", "pasta", "paste", "spaghet", "macaroane", "noodle", "taitei", "flour", "faina",
        "sugar", "zahar", "salt", "sare", "oil", "ulei", "olive", "masline", "vinegar", "otet", "honey",
        "miere", "jam", "gem", "dulceata", "cereal", "cereale", "oats", "ovaz", "fulgi", "malai", "gris",
        "beans", "fasole", "lentil", "linte", "naut", "chickpea", "conserv", "canned", "ketchup", "mustar",
        "mustard", "maioneza", "mayo", "sauce", "sos", "bulion", "pasta de tomate", "spice", "condiment",
        "piper", "boia", "oregano", "busuioc", "cimbru", "scortisoara", "drojdie", "yeast", "praf de copt",
        "baking", "vanilie", "cacao", "nutella", "unt de arahide", "peanut butter", "zacusca", "muraturi",
        "pickles", "supa", "soup", "bors", "quinoa", "cuscus", "couscous", "pesmet", "amidon",
    ),
)
