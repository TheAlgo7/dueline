package com.thealgothrim.dueline.core

/**
 * The picture on a row, as src/ui/marks.ts: Spotify's logo for Spotify, a milk bottle for the
 * milkman, a P for parking. Logos are bundled Simple Icons paths drawn in the row's state colour,
 * never the brand's (Spotify green would read as "paid"). Nothing is fetched, so no one learns
 * which subscriptions you pay for. Everyday payments match English and Hinglish words.
 */
sealed interface Mark {
  val name: String

  /** A service logo; [key] names the si_<key> drawable. */
  data class Brand(override val name: String, val key: String) : Mark

  /** Brands that asked Simple Icons to drop their mark get an initial. */
  data class Letter(override val name: String, val letter: String) : Mark

  /** An everyday icon; [icon] names the lu_<icon> drawable. */
  data class Everyday(override val name: String, val icon: String) : Mark
}

object Marks {
  private class Rule(val name: String, val icon: String?, val letter: String?, words: String, val hosts: List<String>) {
    val words = Regex(words)
  }

  private class Everyday(val name: String, val icon: String, words: String) {
    val words = Regex(words)
  }

  // Order matters: the more specific name first (YouTube Music before YouTube).
  private val RULES =
      listOf(
      Rule("Spotify", "spotify", null, "\\bspotify\\b", listOf("spotify.com")),
      Rule("Claude", "claude", null, "\\b(claude|anthropic)\\b", listOf("claude.ai", "claude.com", "anthropic.com")),
      Rule("ChatGPT", "openai", null, "\\b(chat ?gpt|openai)\\b", listOf("chatgpt.com", "openai.com")),
      Rule("Perplexity", "perplexity", null, "\\bperplexity\\b", listOf("perplexity.ai")),
      Rule("Cursor", "cursor", null, "\\bcursor\\b", listOf("cursor.com", "cursor.sh")),
      Rule("Gemini", "gemini", null, "\\b(gemini|google ai)\\b", listOf("gemini.google.com")),
      Rule("Google One", "google", null, "\\bgoogle one\\b", listOf("one.google.com")),
      Rule("Google Play", "googleplay", null, "\\bgoogle play\\b", listOf("play.google.com")),
      Rule("Netflix", "netflix", null, "\\bnetflix\\b", listOf("netflix.com")),
      Rule("YouTube Music", "youtubemusic", null, "\\byoutube music\\b", listOf("music.youtube.com")),
      Rule("YouTube", "youtube", null, "\\byoutube\\b", listOf("youtube.com")),
      Rule("Hotstar", null, "H", "\\b(hotstar|jiohotstar)\\b", listOf("hotstar.com")),
      Rule("Prime", null, "P", "\\b(amazon prime|prime video)\\b", listOf("primevideo.com")),
      Rule("Apple Music", "applemusic", null, "\\bapple music\\b", listOf("music.apple.com")),
      Rule("Apple TV", "appletv", null, "\\bapple tv\\b", listOf("tv.apple.com")),
      Rule("iCloud", "icloud", null, "\\bicloud\\b", listOf("icloud.com")),
      Rule("Apple", "apple", null, "\\bapple\\b", listOf("apple.com")),
      Rule("Jio", "jio", null, "\\bjio\\b", listOf("jio.com")),
      Rule("Airtel", "airtel", null, "\\bairtel\\b", listOf("airtel.in")),
      Rule("Vi", null, "Vi", "^vi\\b|\\bvodafone idea\\b", listOf("myvi.in")),
      Rule("GitHub", "github", null, "\\b(github|copilot)\\b", listOf("github.com")),
      Rule("Vercel", "vercel", null, "\\bvercel\\b", listOf("vercel.com")),
      Rule("Cloudflare", "cloudflare", null, "\\bcloudflare\\b", listOf("cloudflare.com")),
      Rule("DigitalOcean", "digitalocean", null, "\\bdigital ?ocean\\b", listOf("digitalocean.com")),
      Rule("Hostinger", "hostinger", null, "\\bhostinger\\b", listOf("hostinger.in", "hostinger.com")),
      Rule("GoDaddy", "godaddy", null, "\\bgodaddy\\b", listOf("godaddy.com")),
      Rule("Namecheap", "namecheap", null, "\\bnamecheap\\b", listOf("namecheap.com")),
      Rule("Zoho", "zoho", null, "\\bzoho\\b", listOf("zoho.com", "zoho.in")),
      Rule("Notion", "notion", null, "\\bnotion\\b", listOf("notion.so", "notion.com")),
      Rule("Figma", "figma", null, "\\bfigma\\b", listOf("figma.com")),
      Rule("Canva", null, "C", "\\bcanva\\b", listOf("canva.com")),
      Rule("LinkedIn", null, "in", "\\blinkedin\\b", listOf("linkedin.com")),
      Rule("Duolingo", "duolingo", null, "\\bduolingo\\b", listOf("duolingo.com")),
      Rule("X", "x", null, "\\b(x premium|twitter)\\b", listOf("x.com", "twitter.com")),
      Rule("Swiggy", "swiggy", null, "\\bswiggy\\b", listOf("swiggy.com")),
      Rule("Zomato", "zomato", null, "\\bzomato\\b", listOf("zomato.com")),
      Rule("Uber", "uber", null, "\\buber\\b", listOf("uber.com")),
      )

  // Specific before general: "Iron Gym" is a gym, not ironing.
  private val EVERYDAY =
      listOf(
      Everyday("Parking", "square_parking", "\\bparking\\b"),
      Everyday("Car wash", "car", "\\bcar ?(wash|washing|clean|cleaning|cleaner|safai|safayi)\\b"),
      Everyday("Driver", "car_front", "\\b(driver|chauffeur)\\b"),
      Everyday("Fuel", "fuel", "\\b(petrol|diesel|fuel|cng)\\b"),
      Everyday("Charging", "plug_zap", "\\b(ev charging|charging|charger)\\b"),
      Everyday("Gym", "dumbbell", "\\b(gym|fitness|workout|cult ?fit|crossfit|yoga|pilates|zumba|trainer)\\b"),
      Everyday("Cleaning", "sparkles", "\\b(maid|bai|house ?help|cleaning|cleaner|safai|jhadu|pocha|kaamwali|kamwali)\\b"),
      Everyday("Cook", "chef_hat", "\\b(cook|chef|khana|maharaj)\\b"),
      Everyday("Tiffin", "utensils_crossed", "\\b(tiffin|dabba|mess|meals?)\\b"),
      Everyday("Milk", "milk", "\\b(milk|doodh|dudh|dairy|milkman)\\b"),
      Everyday("Newspaper", "newspaper", "\\b(newspaper|news ?paper|akhbar|paper ?wala)\\b"),
      Everyday("Groceries", "shopping_basket", "\\b(grocery|groceries|kirana|ration|blinkit|zepto|bigbasket)\\b"),
      Everyday("Vegetables", "carrot", "\\b(sabzi|sabji|vegetables?|veggies|fruits?)\\b"),
      Everyday("Water", "droplets", "\\b(water|bisleri|jal)\\b"),
      Everyday("Gas", "flame", "\\b(gas|lpg|cylinder|png|indane)\\b"),
      Everyday("Laundry", "washing_machine", "\\b(laundry|dhobi|dry ?clean|dry ?cleaning|washing)\\b"),
      Everyday("Ironing", "shirt", "\\b(iron|ironing|istri|press ?wala)\\b"),
      Everyday("School", "school", "\\b(school|schooling)\\b"),
      Everyday("Tuition", "graduation_cap", "\\b(tuition|tution|tutor|coaching|classes|class|college|course)\\b"),
      Everyday("Music class", "music", "\\b(music|guitar|piano|dance|singing|vocal)\\b"),
      Everyday("Salon", "scissors", "\\b(salon|barber|haircut|parlou?r|spa)\\b"),
      Everyday("Medicine", "pill", "\\b(medicines?|pharmacy|chemist|tablets?)\\b"),
      Everyday("Doctor", "stethoscope", "\\b(doctor|clinic|physio|physiotherapy|therapy|therapist|dentist|hospital|checkup)\\b"),
      Everyday("Pet", "paw_print", "\\b(pets?|dog|cat|vet|grooming|walker)\\b"),
      Everyday("Garden", "sprout", "\\b(gardener|garden|mali|plants?)\\b"),
      Everyday("Society", "building_2", "\\b(maintenance|society|rwa|association)\\b"),
      Everyday("Guard", "shield", "\\b(guard|chowkidar|watchman|gatekeeper)\\b"),
      Everyday("Garbage", "trash_2", "\\b(garbage|kachra|kooda|kuda|waste|trash)\\b"),
      Everyday("Repairs", "wrench", "\\b(plumber|electrician|carpenter|repair|repairs|mechanic|ac service)\\b"),
      Everyday("TV", "tv", "\\b(cable|dth|tata ?play|dish ?tv|d2h|set ?top)\\b"),
      Everyday("Metro", "train_front", "\\b(metro|bus pass|train pass)\\b"),
      Everyday("Rent", "house", "\\b(rent|kiraya|pg|hostel)\\b"),
      Everyday("Family", "hand_heart", "\\b(pocket money|allowance|mom|mum|mummy|maa|dad|papa|daddy|sister|brother|bhai|didi|donation|charity|temple|mandir|gurudwara|church|masjid|daan|zakat)\\b"),
      Everyday("Pay back", "hand_coins", "\\b(udhaar|udhar|borrowed|pay ?back|repay)\\b"),
      )

  private val cache = HashMap<String, Mark?>()

  fun forObligation(title: String, url: String?): Mark? {
    val key = "$title\n${url ?: ""}"
    if (cache.containsKey(key)) return cache[key]
    val t = title.lowercase()
    val host = Upi.hostOf(url)
    val rule =
        RULES.firstOrNull { it.words.containsMatchIn(t) }
            ?: if (host.isNotEmpty()) RULES.firstOrNull { r -> r.hosts.any { host == it || host.endsWith(".$it") } } else null
    val mark: Mark? =
        when {
          rule != null && rule.icon != null -> Mark.Brand(rule.name, rule.icon)
          rule != null -> Mark.Letter(rule.name, rule.letter ?: rule.name.take(1))
          else -> EVERYDAY.firstOrNull { it.words.containsMatchIn(t) }?.let { Mark.Everyday(it.name, it.icon) }
        }
    synchronized(cache) { cache[key] = mark }
    return mark
  }

  fun of(ob: Obligation) = forObligation(ob.title, ob.url)

  /** A payee's picture: what you pay them for, or failing that their name and note. */
  fun payee(p: Payee, obligations: List<Obligation>): Mark? {
    val ob = obligations.firstOrNull { it.payeeId == p.id && it.active }
    return ob?.let { of(it) } ?: forObligation("${p.name} ${p.note}", null)
  }
}
