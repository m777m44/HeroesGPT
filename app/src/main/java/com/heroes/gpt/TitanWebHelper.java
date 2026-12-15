package com.heroes.gpt;

import android.content.Context;

/**
 * Shared JS/CSS runtime bridge for the embedded dark-ps workspace (HEROESGPT Studio).
 * 1) Synchronizes the WebView's live colors, surfaces, accent gradient, and corner radius
 *    with the currently selected BuddyTheme preset (16 presets, Dark & Light modes).
 * 2) Cleanly unifies user-facing UI brand labels ("HEROES" / "تايتان") to "HEROESGPT"
 *    while preserving third-party license attribution notices intact.
 */
public final class TitanWebHelper {

    private TitanWebHelper() {}

    /** Builds JavaScript that injects HEROESGPT theme CSS + live UI label unification. */
    public static String buildSyncScript(Context c) {
        boolean light = BuddyTheme.isLight(c);
        String bg = BuddyTheme.toHex(BuddyTheme.bg(c));
        String surface = BuddyTheme.toHex(BuddyTheme.surfaceSolid(c));
        String surface2 = BuddyTheme.toHex(BuddyTheme.blend(BuddyTheme.surfaceSolid(c),
                light ? 0xFF000000 : 0xFFFFFFFF, 0.06f));
        String border = BuddyTheme.toHex(light ? 0xFFD6D3CD : BuddyTheme.getPreset(c).darkBorder);
        String text = BuddyTheme.toHex(BuddyTheme.text(c));
        String dim = BuddyTheme.toHex(BuddyTheme.textDim(c));
        String acc = BuddyTheme.toHex(BuddyTheme.accent(c));
        String acc2 = BuddyTheme.toHex(BuddyTheme.accent2(c));
        int radius = BuddyTheme.cardRadiusDp(c);
        String mode = light ? "light" : "dark";

        String glassBg = light ? "rgba(255,255,255,0.72)" : "rgba(18,22,30,0.68)";
        String glassCard = light ? "rgba(255,255,255,0.78)" : "rgba(24,29,40,0.62)";
        String glassBorder = light ? "rgba(0,0,0,0.08)" : "rgba(255,255,255,0.10)";
        String css = ":root{--bg:" + bg + "!important;--side:" + glassBg + "!important;"
                + "--card:" + glassCard + "!important;--tile:" + surface2 + "!important;"
                + "--line:" + border + "!important;--text:" + text + "!important;"
                + "--muted:" + dim + "!important;--hi:" + acc + "!important;"
                + "--accent:" + acc + "!important;--accent2:" + acc2 + "!important;}"
                + "html,body,#root{background:" + bg + "!important;color:" + text + "!important;}"
                + ".side,.sidebar,.modal,.sheet,.ap-card,.composer,.box,.card,.panel{"
                + "backdrop-filter:blur(18px) saturate(140%)!important;"
                + "-webkit-backdrop-filter:blur(18px) saturate(140%)!important;"
                + "border-color:" + glassBorder + "!important;}"
                + ".side,.sidebar{background:" + glassBg + "!important;}"
                + ".ap-card,.composer,.box,.card,.modal,.sheet{background:" + glassCard + "!important;}"
                + "button.send,.btn.primary,.ap-done{background:linear-gradient(135deg," + acc + "," + acc2 + ")!important;color:#fff!important;border:none!important;box-shadow:0 6px 20px " + acc + "33!important;}"
                + ".ap-card,.composer,.box{border-radius:" + radius + "px!important;}"
                + "::selection{background:" + acc + "44!important;}";

        return "(function(){"
                + "try{"
                + "document.documentElement.setAttribute('data-theme','" + mode + "');"
                + "var st=document.getElementById('heroesgpt-theme-css');"
                + "if(!st){st=document.createElement('style');st.id='heroesgpt-theme-css';document.head.appendChild(st);}"
                + "st.textContent=" + quoteJs(css) + ";"
                + "if(document.title&&/titan|tital|dark\\s*ps|ps[-\\s]?agent|nexus/i.test(document.title)){document.title=document.title.replace(/\\b(TITAN\\s*PS|TITAL\\s*PS|DARK\\s*PS|dark-ps|Ps[-\\s]?Agent|Titan|NEXUS)\\b/gi,'HEROES');}"
                + "if(!window.__heroesBrandInit){"
                + "window.__heroesBrandInit=true;"
                + "var reBrand=/\\b(TITAN\\s*PS|TITAL\\s*PS|DARK\\s*PS|dark-ps|Ps[-\\s]?Agent|Titan)\\b/gi;"
                + "var reNexus=/\\bNEXUS\\b/g;"
                + "var reAr=/تايتان|تيتان|دارك\\s*بي\\s*اس|نيكسس/g;"
                + "function cleanNode(root){"
                + "if(!root)return;"
                + "try{"
                + "var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null,false);"
                + "var n;while((n=w.nextNode())){"
                + "var p=n.parentElement;if(!p)continue;"
                + "var tag=p.tagName;if(tag==='SCRIPT'||tag==='STYLE'||tag==='CODE'||tag==='PRE'||tag==='TEXTAREA')continue;"
                + "var v=n.nodeValue;if(!v)continue;"
                + "if(/Licensed under|DarkPs\\/FanuonAI|Ps-NC-1\\.0|NonCommercial/i.test(p.textContent||''))continue;"
                + "if(reBrand.test(v)||reNexus.test(v)||reAr.test(v)){"
                + "reBrand.lastIndex=0;reNexus.lastIndex=0;reAr.lastIndex=0;"
                + "n.nodeValue=v.replace(reBrand,'HEROES').replace(reNexus,'HEROES').replace(reAr,'HEROES');}"
                + "}"
                + "var els=root.querySelectorAll?root.querySelectorAll('[placeholder],[aria-label],[title]'):[];"
                + "for(var i=0;i<els.length;i++){var el=els[i];"
                + "['placeholder','aria-label','title'].forEach(function(a){"
                + "var av=el.getAttribute(a);if(av&&(reBrand.test(av)||reNexus.test(av)||reAr.test(av))){"
                + "reBrand.lastIndex=0;reNexus.lastIndex=0;reAr.lastIndex=0;"
                + "el.setAttribute(a,av.replace(reBrand,'HEROES').replace(reNexus,'HEROES').replace(reAr,'HEROES'));"
                + "}});}"
                + "if(document.title&&/titan|tital|dark\\s*ps|ps[-\\s]?agent|nexus/i.test(document.title))document.title=document.title.replace(reBrand,'HEROES').replace(reNexus,'HEROES');"
                + "}catch(e){}}"
                + "cleanNode(document.body||document.documentElement);"
                + "var pending=false;"
                + "new MutationObserver(function(){if(pending)return;pending=true;"
                + "requestAnimationFrame(function(){pending=false;cleanNode(document.body);});"
                + "}).observe(document.documentElement,{childList:true,subtree:true,characterData:true});"
                + "}"
                + "}catch(e){}})();";
    }

    public static String quoteJs(String value) {
        return "'" + (value == null ? "" : value
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\n", "\\n")
                .replace("\r", "")) + "'";
    }
}
