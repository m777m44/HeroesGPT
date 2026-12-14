package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * v28 — the "All Source Themes" gallery: named colour themes grouped by family, generated from
 * compact rows. Surfaces are derived from the accent hue so every theme is a complete palette.
 * Pure Java (no Android) so it is covered by JVM tests.
 */
public final class ThemeCatalog {

    /** One complete theme palette (colours are opaque ARGB ints). */
    public static final class Spec {
        public String id, name, nameAr, source, mode;
        public int accent1, accent2, accent3;
        public int darkBg, darkSurface, darkSurface2, darkBorder;
        public int lightBg, lightSurface;
    }

    /** Rows: id | name | Arabic name | family | default mode | accent1 | accent2 | accent3 | optional dark background. */
    private static final String[] ROWS = {
            "antigem_amber_dark|AntiGem Amber|عنبر AntiGem|AntiGem|dark|D97706|B45309|F59E0B|181816",
            "antigem_amber_light|AntiGem Day|نهار AntiGem|AntiGem|light|D97706|B45309|F59E0B|",
            "antigem_violet|AntiGem Violet|بنفسج AntiGem|AntiGem|dark|A78BFA|8B5CF6|C4B5FD|14102B",
            "antigem_obsidian|AntiGem Obsidian|أوبسيديان AntiGem|AntiGem|dark|F59E0B|D97706|B45309|111111",
            "nature_emerald_forest|Emerald Forest|غابة زمردية|Nature|dark|10B981|34D399|A3E635|",
            "nature_morning_mist|Morning Mist|ضباب الصباح|Nature|dark|7DD3FC|A7F3D0|E0F2FE|",
            "nature_autumn_leaves|Autumn Leaves|أوراق الخريف|Nature|dark|EA580C|F59E0B|B45309|",
            "nature_cherry_blossom|Cherry Blossom|أزهار الكرز|Nature|dark|F9A8D4|FBCFE8|F472B6|",
            "nature_spring_meadow|Spring Meadow|مرج الربيع|Nature|dark|84CC16|22C55E|FDE047|",
            "nature_deep_jungle|Deep Jungle|أدغال عميقة|Nature|dark|15803D|4ADE80|65A30D|",
            "nature_bamboo_grove|Bamboo Grove|بستان الخيزران|Nature|dark|65A30D|BEF264|16A34A|",
            "nature_mountain_lake|Mountain Lake|بحيرة الجبل|Nature|dark|0EA5E9|2DD4BF|38BDF8|",
            "nature_lavender_field|Lavender Field|حقل اللافندر|Nature|dark|A78BFA|C4B5FD|F0ABFC|",
            "nature_wild_moss|Wild Moss|طحلب بري|Nature|dark|4D7C0F|A3E635|86EFAC|",
            "nature_northern_lights|Northern Lights|الشفق القطبي|Nature|dark|22D3EE|34D399|A78BFA|",
            "nature_rainy_day|Rainy Day|يوم ماطر|Nature|dark|64748B|94A3B8|38BDF8|",
            "ocean_coral_reef|Coral Reef|شعاب مرجانية|Ocean|dark|FB7185|22D3EE|FDBA74|",
            "ocean_deep_sea|Deep Sea|أعماق البحر|Ocean|dark|0369A1|0EA5E9|06B6D4|",
            "ocean_lagoon|Lagoon|بحيرة شاطئية|Ocean|dark|2DD4BF|5EEAD4|67E8F9|",
            "ocean_tidal_wave|Tidal Wave|موجة عاتية|Ocean|dark|3B82F6|22D3EE|93C5FD|",
            "ocean_pearl_diver|Pearl Diver|غوّاص اللؤلؤ|Ocean|dark|E0F2FE|7DD3FC|F5D0FE|",
            "ocean_arctic_ice|Arctic Ice|جليد القطب|Ocean|dark|BAE6FD|E0F2FE|A5B4FC|",
            "ocean_blue_whale|Blue Whale|الحوت الأزرق|Ocean|dark|1D4ED8|60A5FA|38BDF8|",
            "ocean_sea_glass|Sea Glass|زجاج البحر|Ocean|dark|6EE7B7|99F6E4|A7F3D0|",
            "ocean_harbor_night|Harbor Night|ليل المرفأ|Ocean|dark|1E40AF|F59E0B|38BDF8|",
            "ocean_jellyfish|Jellyfish|قنديل البحر|Ocean|dark|E879F9|67E8F9|C084FC|",
            "sunset_golden_hour|Golden Hour|الساعة الذهبية|Sunset|dark|F59E0B|FBBF24|FB923C|",
            "sunset_desert_dusk|Desert Dusk|غسق الصحراء|Sunset|dark|EA580C|F472B6|FDBA74|",
            "sunset_crimson_sky|Crimson Sky|سماء قرمزية|Sunset|dark|E11D48|FB7185|F97316|",
            "sunset_peach_horizon|Peach Horizon|أفق خوخي|Sunset|dark|FDBA74|FDA4AF|FDE68A|",
            "sunset_twilight|Twilight|الشفق|Sunset|dark|7C3AED|F472B6|FB923C|",
            "sunset_ember_glow|Ember Glow|وهج الجمر|Sunset|dark|DC2626|F97316|FACC15|",
            "sunset_rose_dawn|Rose Dawn|فجر وردي|Sunset|dark|FB7185|FDA4AF|FCD34D|",
            "sunset_sahara|Sahara|الصحراء الكبرى|Sunset|dark|D97706|FCD34D|B45309|",
            "sunset_flamingo|Flamingo|فلامنغو|Sunset|dark|F472B6|FB7185|FDBA74|",
            "sunset_volcano|Volcano|بركان|Sunset|dark|B91C1C|F97316|FDE047|",
            "anime_sakura_night|Sakura Night|ليلة الساكورا|Anime|dark|F472B6|A78BFA|67E8F9|",
            "anime_neo_tokyo|Neo Tokyo|نيو طوكيو|Anime|dark|F43F5E|22D3EE|A855F7|",
            "anime_spirit_blue|Spirit Blue|أزرق الأرواح|Anime|dark|38BDF8|818CF8|F0ABFC|",
            "anime_magical_girl|Magical Girl|الفتاة الساحرة|Anime|dark|F0ABFC|FDE047|7DD3FC|",
            "anime_shonen_flame|Shonen Flame|لهيب الشونن|Anime|dark|F97316|FACC15|EF4444|",
            "anime_moonlit_shrine|Moonlit Shrine|معبد تحت القمر|Anime|dark|C4B5FD|FCA5A5|FDE68A|",
            "anime_mecha_steel|Mecha Steel|فولاذ الميكا|Anime|dark|94A3B8|38BDF8|F43F5E|",
            "anime_ghibli_meadow|Ghibli Meadow|مرج جيبلي|Anime|dark|86EFAC|7DD3FC|FDE68A|",
            "anime_cyber_idol|Cyber Idol|نجمة سايبر|Anime|dark|E879F9|22D3EE|FDE047|",
            "anime_kitsune|Kitsune|كيتسوني|Anime|dark|FB923C|FDE68A|F43F5E|",
            "anime_starry_sky|Starry Sky|سماء النجوم|Anime|dark|818CF8|C084FC|FDE047|",
            "anime_ramen_shop|Ramen Shop|متجر الرامن|Anime|dark|EF4444|FCD34D|FB923C|",
            "pets_ginger_cat|Ginger Cat|قط برتقالي|Pets|dark|FB923C|FED7AA|FDE68A|",
            "pets_husky_eyes|Husky Eyes|عيون الهاسكي|Pets|dark|7DD3FC|E2E8F0|38BDF8|",
            "pets_golden_retriever|Golden Retriever|غولدن ريتريفر|Pets|dark|F59E0B|FDE68A|D97706|",
            "pets_black_kitten|Black Kitten|قطة سوداء|Pets|dark|A3E635|FDE047|94A3B8|",
            "pets_parrot|Parrot|ببغاء|Pets|dark|22C55E|EF4444|FACC15|",
            "pets_bunny_pink|Bunny Pink|أرنب وردي|Pets|dark|FBCFE8|F9A8D4|E9D5FF|",
            "pets_koi_pond|Koi Pond|بركة الكوي|Pets|dark|F97316|38BDF8|FDE68A|",
            "pets_panda|Panda|باندا|Pets|dark|E5E7EB|86EFAC|94A3B8|",
            "pets_fox_tail|Fox Tail|ذيل الثعلب|Pets|dark|EA580C|FDBA74|FEF3C7|",
            "pets_peacock|Peacock|طاووس|Pets|dark|0D9488|3B82F6|A3E635|",
            "pets_hedgehog|Hedgehog|قنفذ|Pets|dark|A8A29E|FCD34D|D6D3D1|",
            "pets_butterfly|Butterfly|فراشة|Pets|dark|C084FC|38BDF8|F472B6|",
            "majestic_royal_gold|Royal Gold|ذهب ملكي|Majestic|dark|EAB308|FDE68A|A16207|",
            "majestic_imperial_purple|Imperial Purple|أرجوان إمبراطوري|Majestic|dark|7E22CE|C084FC|EAB308|",
            "majestic_sapphire_crown|Sapphire Crown|تاج الياقوت|Majestic|dark|2563EB|93C5FD|FDE047|",
            "majestic_ruby_throne|Ruby Throne|عرش الياقوت الأحمر|Majestic|dark|BE123C|FB7185|FCD34D|",
            "majestic_emerald_palace|Emerald Palace|قصر الزمرد|Majestic|dark|047857|34D399|FDE68A|",
            "majestic_obsidian|Obsidian|سبج|Majestic|dark|A1A1AA|E4E4E7|EAB308|",
            "majestic_pearl_ivory|Pearl Ivory|عاج لؤلؤي|Majestic|dark|F7EFE6|F2B880|D77757|",
            "majestic_dragon_scale|Dragon Scale|حراشف التنين|Majestic|dark|DC2626|EAB308|059669|",
            "majestic_phoenix|Phoenix|العنقاء|Majestic|dark|F97316|EF4444|FDE047|",
            "majestic_lion_heart|Lion Heart|قلب الأسد|Majestic|dark|D97706|FCD34D|92400E|",
            "majestic_eagle_peak|Eagle Peak|قمة النسر|Majestic|dark|78716C|FCD34D|38BDF8|",
            "majestic_marble_hall|Marble Hall|قاعة الرخام|Majestic|dark|D6D3D1|A8A29E|EAB308|",
            "space_nebula|Nebula|سديم|Space|dark|A855F7|EC4899|38BDF8|",
            "space_milky_way|Milky Way|درب التبانة|Space|dark|818CF8|E0E7FF|FDE68A|",
            "space_supernova|Supernova|مستعر أعظم|Space|dark|F43F5E|FACC15|A855F7|",
            "space_event_horizon|Event Horizon|أفق الحدث|Space|dark|6366F1|F97316|22D3EE|",
            "space_mars_dust|Mars Dust|غبار المريخ|Space|dark|C2410C|FDBA74|B91C1C|",
            "space_saturn_rings|Saturn Rings|حلقات زحل|Space|dark|FCD34D|D6D3D1|A78BFA|",
            "space_comet_tail|Comet Tail|ذيل المذنب|Space|dark|67E8F9|E0F2FE|818CF8|",
            "space_dark_matter|Dark Matter|المادة المظلمة|Space|dark|52525B|A78BFA|22D3EE|",
            "space_pulsar|Pulsar|نجم نابض|Space|dark|22D3EE|A3E635|F0ABFC|",
            "space_lunar_base|Lunar Base|قاعدة قمرية|Space|dark|CBD5E1|94A3B8|60A5FA|",
            "neon_laser_pink|Laser Pink|ليزر وردي|Neon|dark|FF2D95|00E5FF|FFE600|",
            "neon_acid_lime|Acid Lime|ليموني حمضي|Neon|dark|B6FF00|00FFA3|00E5FF|",
            "neon_electric_blue|Electric Blue|أزرق كهربائي|Neon|dark|00B3FF|7C4DFF|00FFC8|",
            "neon_synthwave|Synthwave|سينث ويف|Neon|dark|FF6AD5|C774E8|94D0FF|",
            "neon_arcade|Arcade|أركيد|Neon|dark|FFD300|FF3D00|00E676|",
            "neon_plasma|Plasma|بلازما|Neon|dark|D500F9|FF1744|00E5FF|",
            "neon_hologram|Hologram|هولوغرام|Neon|dark|5EFCE8|736EFE|FF9DE4|",
            "neon_night_city|Night City|مدينة الليل|Neon|dark|FCEE0A|00F0FF|FF003C|",
            "neon_glow_stick|Glow Stick|عصا مضيئة|Neon|dark|39FF14|FF10F0|1F51FF|",
            "neon_vapor|Vapor|بخار|Neon|dark|FF71CE|01CDFE|B967FF|",
            "editor_dracula|Dracula|دراكولا|Editor|dark|BD93F9|FF79C6|8BE9FD|282A36",
            "editor_nord|Nord|نورد|Editor|dark|88C0D0|81A1C1|A3BE8C|2E3440",
            "editor_monokai|Monokai|مونوكاي|Editor|dark|A6E22E|F92672|66D9EF|272822",
            "editor_solarized_dark|Solarized Dark|سولارايزد داكن|Editor|dark|268BD2|2AA198|B58900|002B36",
            "editor_gruvbox|Gruvbox|غروف بوكس|Editor|dark|FABD2F|FE8019|B8BB26|282828",
            "editor_tokyo_night|Tokyo Night|ليل طوكيو|Editor|dark|7AA2F7|BB9AF7|7DCFFF|1A1B26",
            "editor_catppuccin_mocha|Catppuccin Mocha|كاتبوتشين موكا|Editor|dark|CBA6F7|F5C2E7|89DCEB|1E1E2E",
            "editor_one_dark|One Dark|ون دارك|Editor|dark|61AFEF|C678DD|98C379|282C34",
            "editor_night_owl|Night Owl|بومة الليل|Editor|dark|82AAFF|C792EA|7FDBCA|011627",
            "editor_ayu_mirage|Ayu Mirage|أيو ميراج|Editor|dark|FFCC66|5CCFE6|D4BFFF|1F2430",
            "editor_github_dark|GitHub Dark|غيت هاب داكن|Editor|dark|58A6FF|3FB950|D2A8FF|0D1117",
            "editor_material_ocean|Material Ocean|ماتيريال أوشن|Editor|dark|82AAFF|C792EA|89DDFF|0F111A",
            "editor_rose_pine|Rose Pine|روز باين|Editor|dark|EBBCBA|C4A7E7|9CCFD8|191724",
            "editor_everforest|Everforest|إيفرفورست|Editor|dark|A7C080|DBBC7F|7FBBB3|2D353B",
            "editor_kanagawa|Kanagawa|كاناغاوا|Editor|dark|7E9CD8|957FB8|E6C384|1F1F28",
            "editor_cobalt|Cobalt|كوبالت|Editor|dark|FFC600|FF9D00|9EFFFF|193549",
            "pastel_cotton_candy|Cotton Candy|غزل البنات|Pastel|light|F472B6|60A5FA|A78BFA|",
            "pastel_mint_cream|Mint Cream|كريمة النعناع|Pastel|light|10B981|14B8A6|84CC16|",
            "pastel_butter|Butter|زبدة|Pastel|light|D97706|F59E0B|EA580C|",
            "pastel_lilac_milk|Lilac Milk|حليب الليلك|Pastel|light|8B5CF6|A855F7|EC4899|",
            "pastel_baby_blue|Baby Blue|أزرق سماوي|Pastel|light|0EA5E9|3B82F6|06B6D4|",
            "pastel_peach_tea|Peach Tea|شاي الخوخ|Pastel|light|F97316|FB7185|F59E0B|",
            "pastel_sage|Sage|مريمية|Pastel|light|4D7C0F|15803D|0D9488|",
            "pastel_rose_water|Rose Water|ماء الورد|Pastel|light|E11D48|F43F5E|DB2777|",
            "pastel_sand_dune|Sand Dune|كثبان رملية|Pastel|light|B45309|A16207|C2410C|",
            "pastel_cloud|Cloud|غيمة|Pastel|light|475569|64748B|0284C7|",
            "pastel_solarized_light|Solarized Light|سولارايزد فاتح|Pastel|light|268BD2|2AA198|CB4B16|",
            "pastel_paper_ink|Paper Ink|حبر على ورق|Pastel|light|1F2937|4B5563|B91C1C|",
            "retro_amber_terminal|Amber Terminal|طرفية كهرمانية|Retro|dark|FFB000|FFCC66|FF8000|",
            "retro_green_phosphor|Green Phosphor|فوسفور أخضر|Retro|dark|33FF66|00CC44|99FF99|",
            "retro_gameboy|Gameboy|غيم بوي|Retro|dark|9BBC0F|8BAC0F|306230|",
            "retro_commodore|Commodore|كومودور|Retro|dark|7C70DA|A5A5FF|50E3C2|",
            "retro_sepia|Sepia|بني داكن|Retro|dark|C8A27A|E6C9A8|A0704A|",
            "retro_vhs|VHS|شريط فيديو|Retro|dark|FF5E8A|5EC8FF|FFE45E|",
            "retro_70s_lounge|70s Lounge|صالة السبعينات|Retro|dark|D97706|B45309|65A30D|",
            "retro_polaroid|Polaroid|بولارويد|Retro|dark|F5E6C8|E8B4B8|A8D5E2|",
            "retro_crt_blue|CRT Blue|شاشة زرقاء|Retro|dark|5599FF|99CCFF|FFFF66|",
            "retro_pixel_quest|Pixel Quest|مغامرة البكسل|Retro|dark|E63946|F1FA8C|457B9D|",
            "candy_bubblegum|Bubblegum|علكة|Candy|dark|FF77B7|FFB3D9|7AE7FF|",
            "candy_blueberry|Blueberry|توت أزرق|Candy|dark|5B6CFF|9AA5FF|FF8FD8|",
            "candy_lemon_drop|Lemon Drop|حلوى الليمون|Candy|dark|FFE04A|FFF3A3|7CF5C4|",
            "candy_grape_soda|Grape Soda|صودا العنب|Candy|dark|9D4EDD|E0AAFF|FF9E00|",
            "candy_watermelon|Watermelon|بطيخ|Candy|dark|FF4D6D|52D681|FFD6E0|",
            "candy_mint_chip|Mint Chip|نعناع بالشوكولاتة|Candy|dark|3DDC97|B8F2E6|8D6E63|",
            "candy_caramel|Caramel|كراميل|Candy|dark|D4A373|FAEDCD|E76F51|",
            "candy_strawberry_milk|Strawberry Milk|حليب الفراولة|Candy|dark|FF8FAB|FFC2D1|FFE5EC|",
            "candy_orange_fizz|Orange Fizz|فوار البرتقال|Candy|dark|FF8C42|FFD166|EF476F|",
            "candy_liquorice|Liquorice|عرق السوس|Candy|dark|6B7280|F43F5E|FDE047|",
            "mono_pure_black|Pure Black|أسود خالص|Mono|dark|E5E5E5|A3A3A3|737373|000000",
            "mono_graphite|Graphite|غرافيت|Mono|dark|D4D4D8|A1A1AA|71717A|111113",
            "mono_steel|Steel|فولاذ|Mono|dark|94A3B8|CBD5E1|64748B|0B1016",
            "mono_ink_blue|Ink Blue|حبر أزرق|Mono|dark|93C5FD|BFDBFE|60A5FA|060A14",
            "mono_blood_moon|Blood Moon|قمر دموي|Mono|dark|F87171|FCA5A5|DC2626|0C0404",
            "mono_forest_mono|Forest Mono|أخضر أحادي|Mono|dark|86EFAC|BBF7D0|4ADE80|040B06",
            "mono_violet_mono|Violet Mono|بنفسجي أحادي|Mono|dark|C4B5FD|DDD6FE|A78BFA|08060F",
            "mono_gold_mono|Gold Mono|ذهبي أحادي|Mono|dark|FCD34D|FDE68A|F59E0B|0B0903",    };

    private static final List<Spec> ALL;

    static {
        List<Spec> list = new ArrayList<>(ROWS.length);
        Set<String> ids = new LinkedHashSet<>();
        for (String row : ROWS) {
            String[] p = row.split("\\|", -1);
            if (p.length < 9 || !ids.add(p[0])) continue;
            Spec s = new Spec();
            s.id = p[0];
            s.name = p[1];
            s.nameAr = p[2];
            s.source = p[3];
            s.mode = "light".equals(p[4]) ? "light" : "dark";
            s.accent1 = hex(p[5]);
            s.accent2 = hex(p[6]);
            s.accent3 = hex(p[7]);
            float[] hsv = rgbToHsv(s.accent1);
            float hue = hsv[0];
            float sat = Math.min(hsv[1], 0.6f);
            if (!p[8].isEmpty()) {
                s.darkBg = hex(p[8]);
                float[] b = rgbToHsv(s.darkBg);
                s.darkSurface = hsvToRgb(b[0], b[1] * 0.92f, Math.min(1f, b[2] + 0.055f));
                s.darkSurface2 = hsvToRgb(b[0], b[1] * 0.86f, Math.min(1f, b[2] + 0.105f));
                s.darkBorder = hsvToRgb(b[0], b[1] * 0.78f, Math.min(1f, b[2] + 0.18f));
            } else {
                s.darkBg = hsvToRgb(hue, sat * 0.55f, 0.040f);
                s.darkSurface = hsvToRgb(hue, sat * 0.48f, 0.088f);
                s.darkSurface2 = hsvToRgb(hue, sat * 0.44f, 0.130f);
                s.darkBorder = hsvToRgb(hue, sat * 0.40f, 0.210f);
            }
            s.lightBg = hsvToRgb(hue, Math.min(0.045f, sat * 0.08f), 0.972f);
            s.lightSurface = 0xFFFFFFFF;
            list.add(s);
        }
        ALL = Collections.unmodifiableList(list);
    }

    private ThemeCatalog() { }

    /** Every generated theme, grouped by family in row order. */
    public static List<Spec> all() { return ALL; }

    public static int size() { return ALL.size(); }

    /** Family names in display order. */
    public static List<String> families() {
        Set<String> out = new LinkedHashSet<>();
        for (Spec s : ALL) out.add(s.source);
        return new ArrayList<>(out);
    }

    public static String familyTitle(String family, boolean arabic) {
        if (!arabic || family == null) return family == null ? "" : family;
        switch (family) {
            case "AntiGem": return "أسلوب AntiGem";
            case "Nature": return "الطبيعة";
            case "Ocean": return "المحيط";
            case "Sunset": return "الغروب";
            case "Anime": return "أنمي";
            case "Pets": return "الحيوانات الأليفة";
            case "Majestic": return "الفخامة";
            case "Space": return "الفضاء";
            case "Neon": return "نيون";
            case "Editor": return "محررات الأكواد";
            case "Pastel": return "باستيل فاتح";
            case "Retro": return "ريترو";
            case "Candy": return "حلوى";
            case "Mono": return "أحادي";
            default: return family;
        }
    }

    // ---- built-in chat wallpapers ----

    /** A chat background: a bundled picture or a painted gradient. */
    public static final class Wallpaper {
        public final String id, category, name, nameAr;
        /** Asset path of a bundled picture, or "" for a painted gradient. */
        public final String asset;
        /** Gradient colours for painted wallpapers and for the gallery tile. */
        public final int c1, c2, c3;

        Wallpaper(String id, String category, String name, String nameAr, String asset, int c1, int c2, int c3) {
            this.id = id;
            this.category = category;
            this.name = name;
            this.nameAr = nameAr;
            this.asset = asset;
            this.c1 = c1;
            this.c2 = c2;
            this.c3 = c3;
        }
    }

    public static final String WALL_NONE = "none";
    public static final String WALL_CUSTOM = "custom";

    private static final Wallpaper[] WALLPAPERS = {
            new Wallpaper("img_nature_forest", "nature", "Misty Forest", "غابة ضبابية", "wallpapers/nature_forest.jpg", 0xFF0F3D2E, 0xFF1F6F54, 0xFF9AD5B5),
            new Wallpaper("img_nature_mountain", "nature", "Mountain Lake", "بحيرة الجبل", "wallpapers/nature_mountain.jpg", 0xFF12324A, 0xFF2F6F8F, 0xFFBFE3F2),
            new Wallpaper("img_anime_sky", "anime", "Anime Sky", "سماء أنمي", "wallpapers/anime_sky.jpg", 0xFF2B2A6B, 0xFF7A5CC9, 0xFFF4A8C8),
            new Wallpaper("img_anime_city", "anime", "Neon Street", "شارع نيون", "wallpapers/anime_city.jpg", 0xFF140B2E, 0xFF5B2A86, 0xFF29C5F6),
            new Wallpaper("img_pets_cat", "pets", "Sleepy Cat", "قطة نائمة", "wallpapers/pets_cat.jpg", 0xFF3A2A1E, 0xFF9C6B3F, 0xFFF1D3A8),
            new Wallpaper("img_pets_dog", "pets", "Happy Puppy", "جرو سعيد", "wallpapers/pets_dog.jpg", 0xFF2E3B2A, 0xFF7C9A5B, 0xFFF3E2B3),
            new Wallpaper("img_majestic_palace", "majestic", "Golden Palace", "القصر الذهبي", "wallpapers/majestic_palace.jpg", 0xFF1E1408, 0xFF8A6A1F, 0xFFF2D27A),
            new Wallpaper("img_majestic_lion", "majestic", "Royal Lion", "الأسد الملكي", "wallpapers/majestic_lion.jpg", 0xFF1A1206, 0xFF7A4E12, 0xFFE9B55A),
            new Wallpaper("grad_aurora", "abstract", "Aurora", "الشفق", "", 0xFF061A2B, 0xFF0E7C7B, 0xFF7C3AED),
            new Wallpaper("grad_sunset", "abstract", "Sunset", "الغروب", "", 0xFF2A0A3A, 0xFFC2410C, 0xFFFBBF24),
            new Wallpaper("grad_ocean", "abstract", "Deep Ocean", "أعماق المحيط", "", 0xFF02101F, 0xFF075985, 0xFF22D3EE),
            new Wallpaper("grad_forest", "abstract", "Forest", "الغابة", "", 0xFF04140C, 0xFF166534, 0xFFA3E635),
            new Wallpaper("grad_rose", "abstract", "Rose Quartz", "كوارتز وردي", "", 0xFF1F0A18, 0xFF9D174D, 0xFFFDA4AF),
            new Wallpaper("grad_royal", "abstract", "Royal Night", "ليل ملكي", "", 0xFF0B0720, 0xFF4C1D95, 0xFFEAB308),
            new Wallpaper("grad_space", "abstract", "Nebula", "سديم", "", 0xFF05030F, 0xFF6D28D9, 0xFFEC4899),
            new Wallpaper("grad_ember", "abstract", "Ember", "جمر", "", 0xFF140503, 0xFF991B1B, 0xFFF97316),
            new Wallpaper("grad_mint", "abstract", "Mint", "نعناع", "", 0xFF03140F, 0xFF0F766E, 0xFF99F6E4),
            new Wallpaper("grad_coral", "abstract", "Coral", "مرجاني", "", 0xFF160A07, 0xFFD77757, 0xFFF2B880),
    };

    public static Wallpaper[] wallpapers() { return WALLPAPERS; }

    public static Wallpaper wallpaperById(String id) {
        if (id == null) return null;
        for (Wallpaper w : WALLPAPERS) if (w.id.equals(id)) return w;
        return null;
    }

    public static String wallpaperCategoryTitle(String category, boolean arabic) {
        switch (category == null ? "" : category) {
            case "nature": return arabic ? "الطبيعة" : "Nature";
            case "anime": return arabic ? "أنمي" : "Anime";
            case "pets": return arabic ? "الحيوانات الأليفة" : "Pets";
            case "majestic": return arabic ? "الفخامة" : "Majestic";
            case "abstract": return arabic ? "تدرجات" : "Gradients";
            default: return category == null ? "" : category;
        }
    }

    // ---- colour maths (same results as android.graphics.Color, without Android) ----

    static int hex(String rgb) {
        return 0xFF000000 | (int) Long.parseLong(rgb.trim(), 16);
    }

    /** @return {hue 0..360, saturation 0..1, value 0..1} */
    public static float[] rgbToHsv(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0f) h = 0f;
        else if (max == r) h = 60f * (((g - b) / d) % 6f);
        else if (max == g) h = 60f * (((b - r) / d) + 2f);
        else h = 60f * (((r - g) / d) + 4f);
        if (h < 0f) h += 360f;
        return new float[]{h, max == 0f ? 0f : d / max, max};
    }

    public static int hsvToRgb(float h, float s, float v) {
        s = Math.max(0f, Math.min(1f, s));
        v = Math.max(0f, Math.min(1f, v));
        float c = v * s;
        float hp = ((h % 360f) + 360f) % 360f / 60f;
        float x = c * (1f - Math.abs(hp % 2f - 1f));
        float r = 0f, g = 0f, b = 0f;
        switch ((int) hp) {
            case 0: r = c; g = x; break;
            case 1: r = x; g = c; break;
            case 2: g = c; b = x; break;
            case 3: g = x; b = c; break;
            case 4: r = x; b = c; break;
            default: r = c; b = x; break;
        }
        float m = v - c;
        return 0xFF000000
                | (Math.round((r + m) * 255f) << 16)
                | (Math.round((g + m) * 255f) << 8)
                | Math.round((b + m) * 255f);
    }

    /** Relative luminance 0..1, used to check that a theme stays readable. */
    public static float luminance(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }
}
