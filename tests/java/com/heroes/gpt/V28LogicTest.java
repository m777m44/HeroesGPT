package com.heroes.gpt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** v28: plan widget, skills, chat memory, themes, plugins and hidden-tool routing. */
public class V28LogicTest {
    private static int checks = 0;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError("FAILED: " + what);
    }

    public static void main(String[] args) {
        plan();
        skills();
        memory();
        themes();
        plugins();
        tools();
        System.out.println("V28LogicTest: " + checks + " checks passed");
    }

    private static void plan() {
        check(PlanParser.parse("just an answer", true) == null, "no plan in plain text");
        check(PlanParser.parse("- [ ] a\n- [x] b", true) == null, "task list without plan tag is not a plan");

        String streaming = "[PLAN]\n1. Design\n2. Build\n3. Test\n[/PLAN]\n[STEP 1]\nDesign text\n[STEP 2]\nBuilding";
        PlanParser.Plan p = PlanParser.parse(streaming, false);
        check(p != null && p.total() == 3, "three steps");
        check(p.steps.get(0).state == PlanParser.DONE, "step 1 done once step 2 starts");
        check(p.steps.get(1).state == PlanParser.ACTIVE, "step 2 active");
        check(p.steps.get(2).state == PlanParser.TODO, "step 3 waiting");
        check(p.completed() == 1 && !p.isComplete(), "1 of 3");
        check(p.completedPercent() == 33, "percentage counts completed steps only");
        check(new PlanParser.Plan().completedPercent() == 0, "empty plan percent");
        check(p.activeIndex() == 1, "active index");
        check(!p.body.contains("[STEP") && !p.body.contains("[PLAN]"), "protocol removed from body");
        check(p.body.contains("Design text") && p.body.contains("Building"), "work text kept");

        PlanParser.Plan done = PlanParser.parse(streaming + "\n[STEP 3]\nTests\n[DONE]\n", true);
        check(done.isComplete(), "all done after [DONE]");
        check(!done.body.contains("[DONE]"), "[DONE] removed");

        PlanParser.Plan cut = PlanParser.parse(streaming, true);
        check(cut.completed() == 1, "a reply that stopped at step 2 does not claim step 2 or 3");
        check(cut.activeIndex() == -1, "nothing is active in a finished reply");

        PlanParser.Plan noMarks = PlanParser.parse("[PLAN]\n- a\n- b\n[/PLAN]\nresult", true);
        check(noMarks.completed() == 0 && !noMarks.isComplete(),
                "finished reply without markers does not invent completed steps");
        PlanParser.Plan noDone = PlanParser.parse("[PLAN]\n1. a\n2. b\n[/PLAN]\n[STEP 2]\npartial", true);
        check(noDone.completed() == 1 && !noDone.isComplete(),
                "last active step without DONE is not marked completed");
        PlanParser.Plan noMarksLive = PlanParser.parse("[PLAN]\n- a\n- b\n[/PLAN]\nres", false);
        check(noMarksLive.steps.get(0).state == PlanParser.ACTIVE, "first step active while streaming");

        PlanParser.Plan open = PlanParser.parse("[PLAN]\n1. one\n2. tw", false);
        check(open != null && open.total() == 2 && open.body.isEmpty(), "plan still being written");
        check(open.completed() == 0, "nothing done while the plan is written");

        PlanParser.Plan explicit = PlanParser.parse("[PLAN]\n1. [x] a\n2. [~] b\n3. [ ] c\n[/PLAN]\nx", true);
        check(explicit.completed() == 1 && explicit.activeIndex() == 1, "explicit boxes win");

        PlanParser.Plan round = PlanParser.parse(explicit.toBlock() + "tail", true);
        check(round.total() == 3 && round.completed() == 1 && round.activeIndex() == 1, "toBlock round trip");
        check("tail".equals(round.body), "body after block");

        PlanParser.Plan fence = PlanParser.parse("```plan\n1. a\n2. b\n```\nHello\n```js\nx()\n```", true);
        check(fence != null && fence.total() == 2, "fenced plan");
        check(fence.body.contains("```js") && fence.body.contains("x()"), "later code fence untouched");

        String code = "[PLAN]\n1. a\n2. b\n[/PLAN]\n```md\n- item one\n- item two\n```";
        PlanParser.Plan withList = PlanParser.parse(code, true);
        check(withList.total() == 2 && withList.body.contains("- item one"), "lists after the plan are not steps");

        check(PlanParser.strip("a\n[STEP 2]\nb", true).equals("a\nb"), "strip markers without a plan");
        check(PlanParser.strip(null, true).isEmpty(), "strip null");

        String[] stages = PlanParser.buildStages(false);
        check(stages.length == 6 && PlanParser.buildStages(true).length == 6, "six build stages");
        check(PlanParser.buildStageIndex("🧠 المعماري التقني · اختيار أفضل التقنيات…") == 0, "architect stage");
        check(PlanParser.buildStageIndex("⚙️ وكيل البناء الأساسي يكتب المشروع…") == 1, "build stage");
        check(PlanParser.buildStageIndex("✨ وكيل التطوير والتحسين يرقّي الأكواد…") == 2, "polish stage");
        check(PlanParser.buildStageIndex("🔬 تشغيل وفحص التطبيق تلقائيًا…") == 3, "run stage");
        check(PlanParser.buildStageIndex("🛠 إصلاح تلقائي للأخطاء (جولة 1/2)…") == 4, "fix stage");
        check(PlanParser.buildStageIndex("🔄 الترقية التلقائية إلى 100/100 (جولة 1/3)…") == 5, "perfect stage");
        check(PlanParser.buildStageIndex("something else") == -1, "unknown stage");
        PlanProgress observed = new PlanProgress(new String[0]);
        observed.advance("Research", "agent A");
        observed.advance("Research", "agent B");
        check(observed.plan().total() == 1 && "agent B".equals(observed.plan().activeDetail),
                "repeated status updates the active stage");
        observed.advance("Build", "agent C");
        check(observed.plan().total() == 2 && observed.plan().completed() == 1,
                "new observed stage advances timeline");
        observed.finish(false);
        check(observed.plan().completed() == 1 && observed.plan().activeIndex() == -1,
                "failed observed stage remains incomplete");
        PlanProgress bounded = new PlanProgress(new String[0]);
        for (int i = 0; i < 30; i++) bounded.advance("stage " + i, "");
        check(bounded.plan().total() == 24 && bounded.plan().activeIndex() == 23,
                "observed timeline fits the persisted plan protocol");

        PlanProgress tracked = new PlanProgress(new String[]{"one", "optional", "three"});
        tracked.activate(0, "architect");
        check(tracked.plan().completedPercent() == 0 && tracked.plan().activeIndex() == 0,
                "active stage has no invented percentage");
        tracked.activate(2, "builder");
        check(tracked.plan().completed() == 1 && tracked.plan().steps.get(1).state == PlanParser.TODO,
                "unvisited optional stage stays pending");
        tracked.finish(false);
        check(tracked.plan().completed() == 1 && tracked.plan().activeIndex() == -1,
                "failed stage not marked complete");
        tracked.activate(2, "retry");
        tracked.finish(true);
        check(tracked.plan().completedPercent() == 66 && tracked.plan().steps.get(1).state == PlanParser.TODO,
                "completed pipeline does not complete unvisited stages");
        PlanParser.Plan persisted = PlanParser.parse(tracked.plan().toBlock(), true);
        check(persisted.completed() == 2 && persisted.steps.get(1).state == PlanParser.TODO,
                "honest status survives serialisation");

        PlanParser.Plan st = PlanParser.fromStages(stages, 2, false);
        check(st.completed() == 2 && st.activeIndex() == 2, "fromStages");
        check(PlanParser.fromStages(stages, 0, true).isComplete(), "fromStages all done");

        StringBuilder many = new StringBuilder("[PLAN]\n");
        for (int i = 1; i <= 60; i++) many.append(i).append(". s\n");
        check(PlanParser.parse(many + "[/PLAN]\n", true).total() <= 24, "step count is capped");
    }

    private static void skills() {
        check(SkillCatalog.size() >= 250, "at least 250 skills, got " + SkillCatalog.size());
        Set<String> ids = new HashSet<>();
        for (SkillCatalog.Skill s : SkillCatalog.all()) {
            check(ids.add(s.id), "unique id " + s.id);
            check(!s.desc.isEmpty(), "desc of " + s.id);
            boolean known = false;
            for (String c : SkillCatalog.CATEGORIES) if (c.equals(s.category)) known = true;
            check(known, "category of " + s.id);
            if (!s.tool.isEmpty()) check(AutoTools.isKnown(s.tool), "tool of " + s.id + ": " + s.tool);
        }
        check(SkillCatalog.inCategory(SkillCatalog.CAT_LIBRARY).size() == 125, "one skill per Heroes Library");
        check(SkillCatalog.byId("build-project-entry") != null, "entrypoint playbook exists");
        check(containsId(SkillCatalog.autoSelect("find project entrypoint", null, 8), "build-project-entry"), "entrypoint guidance selected");
        check(SkillCatalog.byId("cloud-code-scope") != null, "cloud coding guidance exists");
        check(SkillCatalog.byId("tool-mahdi-editor") != null, "editor skill");
        check(SkillCatalog.byId("tool-app-emulator") != null, "emulator skill");
        check(SkillCatalog.byId("tool-linux-sandbox") != null, "linux skill");
        check(SkillCatalog.byId("tool-cloud-claude-code") != null, "claude code skill");
        // the 33 skills of v27 keep their ids
        for (String old : new String[]{"accessibility", "agent-architecture", "agent-memory",
                "browser-screenshots", "software-development", "web-development"}) {
            check(SkillCatalog.byId(old) != null, "legacy skill " + old);
        }

        List<SkillCatalog.Skill> game = SkillCatalog.autoSelect("اصنع لي لعبة سباق سيارات", null, 8);
        check(containsId(game, "game-dev-2d") && containsId(game, "game-physics"), "Arabic game request");
        check(containsId(game, "agent-planning"), "always-on skills included");
        int alwaysOn = 0;
        for (SkillCatalog.Skill s : SkillCatalog.all()) if (s.always) alwaysOn++;
        check(game.size() <= 8 + alwaysOn, "bounded selection");

        List<SkillCatalog.Skill> emu = SkillCatalog.autoSelect("run the app in the emulator please", null, 8);
        check(containsId(emu, "tool-app-emulator"), "emulator request");
        check(SkillCatalog.promptBlock(emu).contains("[[tool:emulator]]"), "tool directive in prompt");

        Set<String> off = new HashSet<>();
        off.add("tool-app-emulator");
        off.add("agent-planning");
        List<SkillCatalog.Skill> emuOff = SkillCatalog.autoSelect("run the app in the emulator please", off, 8);
        check(!containsId(emuOff, "tool-app-emulator"), "disabled skill is never selected");
        check(!containsId(emuOff, "agent-planning"), "disabled always-on skill is not selected");

        check(!containsId(SkillCatalog.autoSelect("start the restart", null, 8), "icons-illustration"),
                "no substring false match");
        check(SkillCatalog.containsWord("build two apks now", "apk"), "plural word match");
        check(!SkillCatalog.containsWord("the capital", "api"), "word boundary");
        check(SkillCatalog.containsWord("اريد لعبة جميلة", "لعبة"), "Arabic substring");

        List<SkillCatalog.Skill> none = SkillCatalog.autoSelect("hi", null, 8);
        for (SkillCatalog.Skill s : none) check(s.always, "only always-on skills for small talk");
        check(SkillCatalog.promptBlock(new ArrayList<>()).isEmpty(), "empty block");

        int libs = 0;
        for (SkillCatalog.Skill s : SkillCatalog.autoSelect(
                "hermes plugin memory spotify telegram blender research finance", null, 8)) {
            if (SkillCatalog.CAT_LIBRARY.equals(s.category)) libs++;
        }
        check(libs <= 2, "at most two library skills");

        String stored = SkillCatalog.joinDisabled(off);
        check(SkillCatalog.parseDisabled(stored).equals(off), "disabled set round trip");
        check(SkillCatalog.parseDisabled("nope,,tool-app-emulator").size() == 1, "unknown ids dropped");
        check(SkillCatalog.enabledCount(off) == SkillCatalog.size() - 2, "enabled count");
        check(SkillCatalog.search("emulator").size() >= 1, "search");
        check(SkillCatalog.search("").size() == SkillCatalog.size(), "empty search lists all");
        for (String c : SkillCatalog.CATEGORIES) {
            check(!SkillCatalog.inCategory(c).isEmpty(), "category has skills: " + c);
            check(!SkillCatalog.categoryTitle(c, true).isEmpty(), "category title");
        }
    }

    private static boolean containsId(List<SkillCatalog.Skill> list, String id) {
        for (SkillCatalog.Skill s : list) if (s.id.equals(id)) return true;
        return false;
    }

    private static void memory() {
        List<String[]> original = new ArrayList<>();
        original.add(new String[]{"user", "private A", "meta"});
        List<String[]> snapshot = ChatMemory.snapshot(original);
        original.get(0)[1] = "private B";
        original.add(new String[]{"user", "later B"});
        String isolated = ChatMemory.build(snapshot, "question", 20000);
        check(isolated.contains("private A") && !isolated.contains("private B")
                && !isolated.contains("later B"), "background context keeps captured values");
        check(ChatMemory.snapshot(null).isEmpty(), "null context snapshot");

        List<String[]> msgs = new ArrayList<>();
        check(ChatMemory.build(msgs, "hello", 20000).contains("المستخدم: hello"), "empty chat");

        // The message being answered is already in the list, followed by the placeholder row,
        // and the text sent to the model has attachment / web context appended to it.
        List<String[]> live = new ArrayList<>();
        live.add(new String[]{"user", "earlier question", ""});
        live.add(new String[]{"ai", "earlier answer", ""});
        live.add(new String[]{"user", "UNIQUE-LATEST question", ""});
        live.add(new String[]{"ai", "Thinking…", ""});
        String sent = ChatMemory.build(live, "UNIQUE-LATEST question\n\n[web results]", 20000);
        check(count(sent, "UNIQUE-LATEST") == 1, "latest message is sent once, got " + count(sent, "UNIQUE-LATEST"));
        check(sent.contains("earlier question") && sent.contains("earlier answer"), "earlier turns kept");
        check(!sent.contains("Thinking…"), "placeholder row is not sent");
        // A trailing assistant answer (regenerate) must not hide the previous user turn.
        List<String[]> regen = new ArrayList<>();
        regen.add(new String[]{"user", "KEEP-ME question", ""});
        regen.add(new String[]{"ai", "real answer", ""});
        String sent2 = ChatMemory.build(regen, "a different follow-up", 20000);
        check(sent2.contains("KEEP-ME question") && sent2.contains("real answer"), "non-matching tail kept");

        msgs.add(new String[]{"user", "FIRST-REQUIREMENT: the app must be blue", ""});
        msgs.add(new String[]{"ai", "Sure.\n**index.html**\n```html\n<html>\n</html>\n```\ndone", ""});
        for (int i = 0; i < 120; i++) {
            msgs.add(new String[]{"user", "request number " + i + " " + repeat("word ", 60), ""});
            msgs.add(new String[]{"ai", "answer number " + i + " " + repeat("text ", 200), ""});
        }
        msgs.add(new String[]{"user", "NEWEST-QUESTION", ""});
        String ctx = ChatMemory.build(msgs, "NEWEST-QUESTION", 20000);
        check(ctx.length() <= 20000 + 600, "context stays inside the budget, got " + ctx.length());
        check(ctx.contains("FIRST-REQUIREMENT"), "the first message is still in the context");
        check(ctx.contains("answer number 119"), "the newest answer is word for word");
        check(ctx.contains("request number 119"), "the newest request is there");
        check(ctx.contains("index.html"), "project files are listed");
        check(count(ctx, "NEWEST-QUESTION") == 1, "latest message appears once");
        check(ctx.indexOf("FIRST-REQUIREMENT") < ctx.indexOf("answer number 119"), "oldest first");
        check(ctx.contains("request number 60"), "a middle turn is still represented");

        List<String[]> small = new ArrayList<>();
        small.add(new String[]{"user", "one", ""});
        small.add(new String[]{"ai", "⚡ HEROESGPT • يفكّر…", ""});
        small.add(new String[]{"ai", "two", ""});
        String s = ChatMemory.build(small, "three", 20000);
        check(s.contains("المستخدم: one") && s.contains("HEROESGPT: two"), "short chat verbatim");
        check(!s.contains("يفكّر"), "placeholders skipped");
        check(!s.contains("ذاكرة المحادثة"), "no digest for a short chat");

        List<String[]> huge = new ArrayList<>();
        huge.add(new String[]{"user", "start", ""});
        huge.add(new String[]{"ai", repeat("x", 90000), ""});
        String h = ChatMemory.build(huge, "next", 20000);
        check(h.length() < 21000, "a huge answer is clipped, got " + h.length());
        check(h.contains("start"), "request before the huge answer survives");

        check(ChatMemory.clip("abc", 100).equals("abc"), "clip keeps short text");
        check(ChatMemory.clip(repeat("a", 1000), 100).length() < 130, "clip bounds long text");
        check(ChatMemory.fileNames("x\n### src/App.java\n```java\nclass A{}\n```\n```css style.css\na{}\n```")
                .toString().equals("[src/App.java, style.css]"), "file names from fences");
        check(ChatMemory.oneLine("a\n\n b   c", 50).equals("a b c"), "oneLine");
        check(ChatMemory.build(null, null, 0).contains("المستخدم: "), "null safe");
    }

    private static void themes() {
        check(ThemeCatalog.size() >= 130, "at least 130 generated themes, got " + ThemeCatalog.size());
        Set<String> ids = new HashSet<>();
        for (ThemeCatalog.Spec t : ThemeCatalog.all()) {
            check(ids.add(t.id), "unique theme id " + t.id);
            check(!t.name.isEmpty() && !t.nameAr.isEmpty(), "names of " + t.id);
            check(ThemeCatalog.luminance(t.darkBg) < 0.22f, "dark background is dark: " + t.id);
            check(ThemeCatalog.luminance(t.lightBg) > 0.85f, "light background is light: " + t.id);
            check(ThemeCatalog.luminance(t.darkSurface) >= ThemeCatalog.luminance(t.darkBg) - 0.001f,
                    "surface not darker than bg: " + t.id);
            check((t.accent1 >>> 24) == 0xFF && (t.darkBg >>> 24) == 0xFF, "opaque colours: " + t.id);
            check("dark".equals(t.mode) || "light".equals(t.mode), "mode of " + t.id);
        }
        check(ThemeCatalog.families().size() >= 12, "families");
        check(ThemeCatalog.families().contains("Anime") && ThemeCatalog.families().contains("Pets")
                && ThemeCatalog.families().contains("Nature") && ThemeCatalog.families().contains("Majestic"),
                "requested families");
        check(ThemeCatalog.hsvToRgb(0f, 1f, 1f) == 0xFFFF0000, "hsv red");
        check(ThemeCatalog.hsvToRgb(120f, 1f, 1f) == 0xFF00FF00, "hsv green");
        check(ThemeCatalog.hsvToRgb(240f, 1f, 1f) == 0xFF0000FF, "hsv blue");
        float[] hsv = ThemeCatalog.rgbToHsv(0xFF336699);
        check(ThemeCatalog.hsvToRgb(hsv[0], hsv[1], hsv[2]) == 0xFF336699, "hsv round trip");
        Set<String> cats = new HashSet<>();
        Set<String> wids = new HashSet<>();
        int pictures = 0;
        for (ThemeCatalog.Wallpaper w : ThemeCatalog.wallpapers()) {
            check(wids.add(w.id), "unique wallpaper " + w.id);
            cats.add(w.category);
            if (!w.asset.isEmpty()) pictures++;
        }
        check(cats.contains("nature") && cats.contains("anime") && cats.contains("pets")
                && cats.contains("majestic"), "wallpaper categories");
        check(pictures == 8, "eight bundled pictures");
        check(ThemeCatalog.wallpaperById("img_pets_cat") != null, "wallpaper lookup");
        check(ThemeCatalog.wallpaperById("zzz") == null, "unknown wallpaper");
    }

    private static void plugins() {
        check(PluginCatalog.all().length >= 12, "plugin count");
        PluginCatalog.Plugin gh = PluginCatalog.byId("github");
        check(gh != null && PluginCatalog.FLOW_DEVICE.equals(gh.flow), "github uses the device flow");
        for (PluginCatalog.Plugin p : PluginCatalog.all()) {
            check(p.tokenHelpUrl.startsWith("https://"), "token page of " + p.id);
            if (p.oauth()) {
                check(p.authUrl.startsWith("https://") && p.tokenUrl.startsWith("https://"), "https endpoints " + p.id);
            }
            if (!p.verify.isEmpty()) {
                check(p.verify.startsWith("GET https://") || p.verify.startsWith("POST https://")
                        || p.verify.startsWith("GRAPHQL https://"), "verify of " + p.id);
            }
        }
        // RFC 7636 appendix B test vector
        check("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM".equals(
                PluginCatalog.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")), "PKCE S256 vector");
        String v = PluginCatalog.newVerifier();
        check(v.length() == 43 && v.matches("[A-Za-z0-9_-]+"), "verifier shape");
        check(!v.equals(PluginCatalog.newVerifier()), "verifiers differ");
        check("Zm9v".equals(PluginCatalog.base64Url("foo".getBytes())), "base64url 3 bytes");
        check("Zm8".equals(PluginCatalog.base64Url("fo".getBytes())), "base64url 2 bytes");
        check("Zg".equals(PluginCatalog.base64Url("f".getBytes())), "base64url 1 byte");

        PluginCatalog.Plugin drive = PluginCatalog.byId("google_drive");
        String url = PluginCatalog.authorizeUrl(drive, "my id", "st&1", "chal");
        check(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?response_type=code"), "authorize base");
        check(url.contains("client_id=my%20id") && url.contains("state=st%261"), "values are encoded");
        check(url.contains("redirect_uri=com.heroes.gpt%3A%2Foauth2redirect"), "redirect uri");
        check(url.contains("code_challenge=chal&code_challenge_method=S256"), "pkce params");
        Map<String, String> q = PluginCatalog.parseQuery("com.heroes.gpt:/oauth2redirect?code=a%2Fb&state=st%261");
        check("a/b".equals(q.get("code")) && "st&1".equals(q.get("state")), "redirect parsing");
        check(PluginCatalog.parseQuery("x:/y").isEmpty() && PluginCatalog.parseQuery(null).isEmpty(), "no query");
        String form = PluginCatalog.tokenForm("id", "", "c d", "ver");
        check(form.contains("grant_type=authorization_code") && form.contains("code=c%20d")
                && form.contains("code_verifier=ver") && !form.contains("client_secret"), "token form");
        check(PluginCatalog.tokenForm("id", "sec", "c", "v").contains("client_secret=sec"), "secret when given");
    }

    private static void tools() {
        check(AutoTools.EDITOR.equals(AutoTools.fromUserPrompt("افتح المحرر")), "open editor (ar)");
        check(AutoTools.EDITOR.equals(AutoTools.fromUserPrompt("Open the editor")), "open editor (en)");
        check(AutoTools.EMULATOR.equals(AutoTools.fromUserPrompt("شغل المحاكي")), "run emulator");
        check(AutoTools.LINUX.equals(AutoTools.fromUserPrompt("افتح لينكس")), "open linux");
        check(AutoTools.CONTROL.equals(AutoTools.fromUserPrompt("open sketchware export")), "sketchware");
        check("cli:mh-claude-code".equals(AutoTools.fromUserPrompt("use claude code")), "claude code");
        check("cli:aider".equals(AutoTools.fromUserPrompt("launch aider")), "aider");
        check("cli:kilo".equals(AutoTools.fromUserPrompt("open codex")), "codex");
        check(AutoTools.fromUserPrompt("اصنع لي محرر نصوص كامل بميزات كثيرة") == null, "a build request is not a tool call");
        check(AutoTools.fromUserPrompt("write an emulator in C for the chip-8 with tests and docs and a readme and "
                + "everything else needed") == null, "long request is not a tool call");
        check(AutoTools.fromUserPrompt("hello") == null && AutoTools.fromUserPrompt(null) == null, "no tool");

        String reply = "Here it is.\n[[tool:emulator]]\nEnjoy [[tool:cli:aider]] [[tool:bogus]]";
        check(AutoTools.directives(reply).toString().equals("[emulator, cli:aider]"), "directives");
        String clean = AutoTools.strip(reply);
        check(!clean.contains("[[tool") && clean.contains("Here it is.") && clean.contains("Enjoy"), "strip");
        check(AutoTools.directives("nothing").isEmpty() && AutoTools.strip(null).isEmpty(), "none");
        check(AutoTools.isKnown("cli:x") && !AutoTools.isKnown("cli:") && !AutoTools.isKnown("rm"), "known tools");
        check(!AutoTools.label("editor", true).isEmpty() && AutoTools.label("cli:aider", false).contains("aider"), "labels");
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder(s.length() * n);
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }

    private static int count(String hay, String needle) {
        int n = 0, at = 0;
        while ((at = hay.indexOf(needle, at)) >= 0) { n++; at += needle.length(); }
        return n;
    }
}
