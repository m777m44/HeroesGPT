package com.heroes.gpt;

import android.content.Context;

/**
 * Shared JS/CSS runtime bridge for the embedded dark-ps workspace (HEROESGPT Studio).
 * 1) Synchronizes the WebView's live colors, surfaces, accent gradient, and corner radius
 *    with the currently selected BuddyTheme preset (16 presets, Dark & Light modes).
 * 2) Cleanly unifies user-facing UI brand labels ("Titan" / "تايتان") to "HEROESGPT"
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

        String css = ":root{--bg:" + bg + "!important;--side:" + surface + "!important;"
                + "--card:" + surface + "!important;--tile:" + surface2 + "!important;"
                + "--line:" + border + "!important;--text:" + text + "!important;"
                + "--muted:" + dim + "!important;--hi:" + acc + "!important;"
                + "--accent:" + acc + "!important;--accent2:" + acc2 + "!important;}"
                + "html,body,#root{background:" + bg + "!important;color:" + text + "!important;}"
                + "button.send,.btn.primary,.ap-done{background:linear-gradient(135deg," + acc + "," + acc2 + ")!important;color:#fff!important;border:none!important;}"
                + ".ap-card,.composer,.box{border-radius:" + radius + "px!important;}"
                + "::selection{background:" + acc + "44!important;}";

        return "(function(){"
                + "try{"
                + "document.documentElement.setAttribute('data-theme','" + mode + "');"
                + "var st=document.getElementById('heroesgpt-theme-css');"
                + "if(!st){st=document.createElement('style');st.id='heroesgpt-theme-css';document.head.appendChild(st);}"
                + "st.textContent=" + quoteJs(css) + ";"
                + "if(document.title&&/titan/i.test(document.title)){document.title=document.title.replace(/\\bTitan\\b/gi,'HEROESGPT');}"
                + "if(!window.__heroesBrandInit){"
                + "window.__heroesBrandInit=true;"
                + "var reEn=/\\bTitan\\b/g;"
                + "var reAr=/تايتان|تيتان/g;"
                + "function cleanNode(root){"
                + "if(!root)return;"
                + "try{"
                + "var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null,false);"
                + "var n;while((n=w.nextNode())){"
                + "var p=n.parentElement;if(!p)continue;"
                + "var tag=p.tagName;if(tag==='SCRIPT'||tag==='STYLE'||tag==='CODE'||tag==='PRE'||tag==='TEXTAREA')continue;"
                + "var v=n.nodeValue;if(!v)continue;"
                + "if(/Licensed under|DarkPs\\/FanuonAI/i.test(p.textContent||''))continue;"
                + "if(v.indexOf('Titan')>=0||v.indexOf('تايتان')>=0||v.indexOf('تيتان')>=0){n.nodeValue=v.replace(reEn,'HEROESGPT').replace(reAr,'HEROESGPT');}"
                + "}"
                + "var els=root.querySelectorAll?root.querySelectorAll('[placeholder],[aria-label],[title]'):[];"
                + "for(var i=0;i<els.length;i++){var el=els[i];"
                + "['placeholder','aria-label','title'].forEach(function(a){"
                + "var av=el.getAttribute(a);if(av&&(av.indexOf('Titan')>=0||av.indexOf('تايتان')>=0||av.indexOf('تيتان')>=0)){"
                + "el.setAttribute(a,av.replace(reEn,'HEROESGPT').replace(reAr,'HEROESGPT'));"
                + "}});}"
                + "if(document.title&&/\\bTitan\\b/i.test(document.title))document.title=document.title.replace(/\\bTitan\\b/gi,'HEROESGPT');"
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
