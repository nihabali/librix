package com.example.reader

import com.example.domain.model.ReadingFontFamily
import org.json.JSONArray
import org.json.JSONObject

data class EpubRenderStyle(
  val bgHexCss: String,
  val textHexCss: String,
  val accentHexCss: String,
  val isDark: Boolean,
  val fontFamily: ReadingFontFamily,
  val fontSizeSp: Int,
  val lineSpacing: Float,
  val paragraphSpacingDp: Int,
  val marginDp: Int,
  val justifyText: Boolean
)

/**
 * Generates safe, namespace-aware JavaScript snippets injected solely by the app
 * via WebView.evaluateJavascript(). All dynamic strings are encoded with JSONObject.quote()
 * and DOM manipulation never uses innerHTML.
 */
object EpubWebViewScripts {

  fun colorIntToCssHex(argb: Long): String {
    val rgb = argb and 0xFFFFFFL
    return String.format("#%06X", rgb)
  }

  fun buildStyleCss(style: EpubRenderStyle): String {
    val fontFaceRules = """
      @font-face {
        font-family: 'LibrixSerif';
        src: url('https://epub.local/__librix_fonts__/instrument_serif.ttf') format('truetype');
        font-display: swap;
      }
      @font-face {
        font-family: 'LibrixSans';
        src: url('https://epub.local/__librix_fonts__/plus_jakarta_sans.ttf') format('truetype');
        font-display: swap;
      }
      @font-face {
        font-family: 'LibrixMono';
        src: url('https://epub.local/__librix_fonts__/jetbrains_mono.ttf') format('truetype');
        font-display: swap;
      }
    """.trimIndent()

    val chosenFamily = when (style.fontFamily) {
      ReadingFontFamily.SERIF -> "'LibrixSerif', Georgia, serif"
      ReadingFontFamily.SANS -> "'LibrixSans', system-ui, sans-serif"
      ReadingFontFamily.MONO -> "'LibrixMono', monospace"
    }
    val align = if (style.justifyText) "justify" else "left"
    val borderCol = if (style.isDark) "rgba(255,255,255,0.18)" else "rgba(0,0,0,0.15)"
    val tableHeadBg = if (style.isDark) "rgba(255,255,255,0.08)" else "rgba(0,0,0,0.05)"
    val linkCol = style.accentHexCss

    return """
      $fontFaceRules
      :root {
        --librix-bg: ${style.bgHexCss};
        --librix-fg: ${style.textHexCss};
        --librix-accent: $linkCol;
      }
      html {
        background-color: ${style.bgHexCss} !important;
        color: ${style.textHexCss} !important;
        font-size: ${style.fontSizeSp}px !important;
        -webkit-text-size-adjust: 100%;
      }
      body {
        background-color: ${style.bgHexCss} !important;
        color: ${style.textHexCss} !important;
        font-family: $chosenFamily !important;
        font-size: ${style.fontSizeSp}px !important;
        line-height: ${style.lineSpacing} !important;
        margin: 0 !important;
        padding: 18px ${style.marginDp}px 88px ${style.marginDp}px !important;
        word-wrap: break-word;
        overflow-wrap: break-word;
        max-width: 100vw !important;
        box-sizing: border-box !important;
      }
      p, li, dd, dt, blockquote {
        color: inherit;
        line-height: ${style.lineSpacing} !important;
        text-align: $align;
      }
      p {
        margin-top: 0;
        margin-bottom: ${style.paragraphSpacingDp}px !important;
      }
      h1, h2, h3, h4, h5, h6 {
        color: ${style.textHexCss};
        font-family: $chosenFamily;
        line-height: 1.28 !important;
        text-align: left;
      }
      a {
        color: $linkCol !important;
        text-decoration-thickness: 1px;
        text-underline-offset: 2px;
      }
      img, video, canvas {
        max-width: 100% !important;
        height: auto !important;
        display: block;
        margin-left: auto;
        margin-right: auto;
        border-radius: 4px;
      }
      svg {
        max-width: 100% !important;
        height: auto !important;
        max-height: 88vh;
        display: block;
        margin-left: auto;
        margin-right: auto;
      }
      figure {
        max-width: 100% !important;
        margin: 12px 0;
      }
      table {
        max-width: 100% !important;
        display: block;
        overflow-x: auto;
        border-collapse: collapse;
        margin: 12px 0;
        font-size: 0.92em;
      }
      th, td {
        border: 1px solid $borderCol;
        padding: 6px 8px;
        vertical-align: top;
      }
      th {
        background-color: $tableHeadBg;
      }
      blockquote {
        border-left: 3px solid $borderCol;
        margin-left: 8px;
        padding-left: 12px;
        opacity: 0.9;
      }
      pre, code {
        max-width: 100% !important;
        overflow-x: auto;
        white-space: pre-wrap;
        word-break: break-word;
      }
      hr {
        border: none;
        border-top: 1px solid $borderCol;
        margin: 18px 0;
      }
      mark[data-librix-hl] {
        color: inherit;
        border-radius: 3px;
        padding: 0 1px;
        cursor: pointer;
      }
      mark.librix-search-hit {
        background-color: rgba(250, 204, 21, 0.55) !important;
        color: #111827 !important;
        border-radius: 3px;
        padding: 0 2px;
      }
      ::selection {
        background: rgba(56, 189, 248, 0.35);
      }
    """.trimIndent()
  }

  fun buildApplyStyleJs(style: EpubRenderStyle): String {
    val cssLiteral = JSONObject.quote(buildStyleCss(style))
    return """
      (function() {
        var ns = 'http://www.w3.org/1999/xhtml';
        var css = $cssLiteral;
        var existing = document.getElementById('librix-reader-style');
        if (!existing) {
          existing = document.createElementNS(ns, 'style');
          existing.setAttribute('id', 'librix-reader-style');
          var head = document.getElementsByTagNameNS('*', 'head')[0] || document.documentElement;
          head.appendChild(existing);
        }
        existing.textContent = css;
        var bg = ${JSONObject.quote(style.bgHexCss)};
        if (document.documentElement) document.documentElement.style.backgroundColor = bg;
        if (document.body) document.body.style.backgroundColor = bg;
        if (window.LibrixBridge && window.LibrixBridge.onMetricsChanged) {
          var sh = Math.max(
            document.documentElement ? document.documentElement.scrollHeight : 0,
            document.body ? document.body.scrollHeight : 0
          );
          var vh = window.innerHeight || 1;
          window.LibrixBridge.onMetricsChanged(window.scrollY || 0, sh, vh);
        }
      })();
    """.trimIndent()
  }

  fun buildBootstrapJs(
    style: EpubRenderStyle,
    initialScrollY: Int,
    initialFragment: String?,
    highlights: List<TextSpanHighlight>,
    searchQuery: String?
  ): String {
    val styleJs = buildApplyStyleJs(style)
    val hlJs = buildApplyHighlightsJs(highlights, style.isDark)
    val fragLiteral = JSONObject.quote(initialFragment.orEmpty())
    val searchLiteral = JSONObject.quote(searchQuery.orEmpty())
    val safeScrollY = initialScrollY.coerceAtLeast(0)

    return """
      (function() {
        $styleJs
        if (!window.__librixBooted) {
          window.__librixBooted = true;

          var reportMetrics = function() {
            if (!window.LibrixBridge || !window.LibrixBridge.onScrollChanged) return;
            var sh = Math.max(
              document.documentElement ? document.documentElement.scrollHeight : 0,
              document.body ? document.body.scrollHeight : 0
            );
            var vh = window.innerHeight || 1;
            var sy = Math.round(window.scrollY || window.pageYOffset || 0);
            window.LibrixBridge.onScrollChanged(sy, sh, vh);
          };

          var scrollTimer = null;
          window.addEventListener('scroll', function() {
            if (scrollTimer) return;
            scrollTimer = setTimeout(function() {
              scrollTimer = null;
              reportMetrics();
            }, 90);
          }, { passive: true });

          window.addEventListener('resize', function() {
            reportMetrics();
          }, { passive: true });

          var selTimer = null;
          document.addEventListener('selectionchange', function() {
            if (selTimer) clearTimeout(selTimer);
            selTimer = setTimeout(function() {
              if (!window.LibrixBridge || !window.LibrixBridge.onSelectionChanged) return;
              var sel = window.getSelection();
              var txt = sel ? String(sel.toString() || '').trim() : '';
              if (txt.length > 1000) txt = txt.substring(0, 1000);
              window.LibrixBridge.onSelectionChanged(txt);
            }, 180);
          });

          function resolveUrl(raw) {
            try {
              return new URL(raw, window.location.href).href;
            } catch (e) {
              return '';
            }
          }

          function svgToDataUrl(svgEl) {
            try {
              var imgs = svgEl.getElementsByTagNameNS('*', 'image');
              if (imgs && imgs.length === 1) {
                var href = imgs[0].getAttribute('href') ||
                  imgs[0].getAttributeNS('http://www.w3.org/1999/xlink', 'href') ||
                  imgs[0].getAttribute('xlink:href');
                if (href) {
                  var resolved = resolveUrl(href);
                  if (resolved && (resolved.indexOf('https://epub.local/') === 0 || resolved.indexOf('data:image/') === 0)) {
                    return resolved;
                  }
                }
              }
              var serializer = new XMLSerializer();
              var str = serializer.serializeToString(svgEl);
              if (str.length > 1500000) return '';
              var bytes = new TextEncoder().encode(str);
              var bin = '';
              var chunk = 0x8000;
              for (var i = 0; i < bytes.length; i += chunk) {
                bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
              }
              return 'data:image/svg+xml;base64,' + btoa(bin);
            } catch (e) {
              return '';
            }
          }

          document.addEventListener('click', function(ev) {
            var target = ev.target;
            if (!target) return;

            var sel = window.getSelection();
            if (sel && String(sel.toString() || '').trim().length > 0) {
              return;
            }

            var node = target;
            while (node && node !== document) {
              var tag = (node.localName || node.tagName || '').toLowerCase();
              if (tag === 'mark' && node.getAttribute && node.getAttribute('data-librix-hl')) {
                var hlId = node.getAttribute('data-librix-hl');
                if (window.LibrixBridge && window.LibrixBridge.onHighlightTap) {
                  ev.preventDefault();
                  ev.stopPropagation();
                  window.LibrixBridge.onHighlightTap(hlId);
                }
                return;
              }
              if (tag === 'a') {
                var href = node.getAttribute('href') || node.getAttribute('xlink:href') || '';
                if (href) {
                  if (href.charAt(0) === '#') {
                    var frag = href.substring(1);
                    var dest = document.getElementById(frag) || document.getElementsByName(frag)[0];
                    if (dest && dest.scrollIntoView) {
                      ev.preventDefault();
                      dest.scrollIntoView({ behavior: 'smooth', block: 'start' });
                      setTimeout(reportMetrics, 300);
                      return;
                    }
                  }
                  var resolved = resolveUrl(href);
                  if (resolved && resolved.indexOf('https://epub.local/') === 0) {
                    ev.preventDefault();
                    ev.stopPropagation();
                    var parts = resolved.split('#');
                    if (window.LibrixBridge && window.LibrixBridge.onInternalLink) {
                      window.LibrixBridge.onInternalLink(parts[0], parts[1] || '');
                    }
                    return;
                  }
                  ev.preventDefault();
                  ev.stopPropagation();
                  return;
                }
              }
              if (tag === 'img') {
                var imgSrc = node.currentSrc || node.getAttribute('src') || '';
                var imgResolved = resolveUrl(imgSrc);
                if (imgResolved && (imgResolved.indexOf('https://epub.local/') === 0 || imgResolved.indexOf('data:image/') === 0)) {
                  if (window.LibrixBridge && window.LibrixBridge.onImageTap) {
                    ev.preventDefault();
                    ev.stopPropagation();
                    window.LibrixBridge.onImageTap(imgResolved);
                  }
                }
                return;
              }
              if (tag === 'svg') {
                var svgUrl = svgToDataUrl(node);
                if (svgUrl && window.LibrixBridge && window.LibrixBridge.onImageTap) {
                  ev.preventDefault();
                  ev.stopPropagation();
                  window.LibrixBridge.onImageTap(svgUrl);
                }
                return;
              }
              node = node.parentNode;
            }
          }, true);
        }

        $hlJs

        var frag = $fragLiteral;
        var sq = $searchLiteral;
        var targetScrollY = $safeScrollY;

        setTimeout(function() {
          if (frag) {
            var el = document.getElementById(frag) || document.getElementsByName(frag)[0];
            if (el && el.scrollIntoView) {
              el.scrollIntoView({ behavior: 'auto', block: 'start' });
            }
          } else if (sq) {
            window.__librixFindAndScroll && window.__librixFindAndScroll(sq);
          } else if (targetScrollY > 0) {
            window.scrollTo(0, targetScrollY);
          }
          var sh = Math.max(
            document.documentElement ? document.documentElement.scrollHeight : 0,
            document.body ? document.body.scrollHeight : 0
          );
          var vh = window.innerHeight || 1;
          if (window.LibrixBridge && window.LibrixBridge.onPageReady) {
            window.LibrixBridge.onPageReady(Math.round(window.scrollY || 0), sh, vh);
          }
        }, 60);
      })();
    """.trimIndent()
  }

  fun buildApplyHighlightsJs(highlights: List<TextSpanHighlight>, isDark: Boolean): String {
    val arr = JSONArray()
    for (h in highlights) {
      if (h.selectedText.isBlank()) continue
      arr.put(
        JSONObject().apply {
          put("id", h.id)
          put("text", h.selectedText)
          put("color", colorIntToCssHex(h.colorArgb))
          put("style", h.style.id)
        }
      )
    }
    val jsonLiteral = arr.toString()
    val bgAlpha = if (isDark) "0.38" else "0.52"
    val ulAlpha = if (isDark) "0.14" else "0.18"
    val stAlpha = if (isDark) "0.18" else "0.24"

    return """
      (function() {
        var ns = 'http://www.w3.org/1999/xhtml';
        var oldMarks = document.querySelectorAll('mark[data-librix-hl]');
        for (var i = 0; i < oldMarks.length; i++) {
          var m = oldMarks[i];
          var parent = m.parentNode;
          if (!parent) continue;
          while (m.firstChild) parent.insertBefore(m.firstChild, m);
          parent.removeChild(m);
          parent.normalize();
        }

        function hexToRgba(hex, alpha) {
          var clean = hex.replace('#', '');
          if (clean.length !== 6) return 'rgba(253,224,71,' + alpha + ')';
          var r = parseInt(clean.substring(0, 2), 16);
          var g = parseInt(clean.substring(2, 4), 16);
          var b = parseInt(clean.substring(4, 6), 16);
          return 'rgba(' + r + ',' + g + ',' + b + ',' + alpha + ')';
        }

        function wrapSnippet(item) {
          var needle = String(item.text || '').trim();
          if (!needle || !document.body) return;
          var needleLower = needle.toLowerCase();
          var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
          var node;
          while ((node = walker.nextNode())) {
            var val = node.nodeValue;
            if (!val || val.length === 0) continue;
            var parentTag = node.parentNode && (node.parentNode.localName || '').toLowerCase();
            if (parentTag === 'script' || parentTag === 'style' || parentTag === 'mark') continue;
            var idx = val.toLowerCase().indexOf(needleLower);
            if (idx >= 0) {
              try {
                var range = document.createRange();
                range.setStart(node, idx);
                range.setEnd(node, Math.min(idx + needle.length, val.length));
                var mark = document.createElementNS(ns, 'mark');
                mark.setAttribute('data-librix-hl', item.id);
                if (item.style === 'underline') {
                  mark.style.backgroundColor = hexToRgba(item.color, $ulAlpha);
                  mark.style.textDecoration = 'underline';
                  mark.style.textDecorationColor = item.color;
                  mark.style.textDecorationThickness = '2px';
                } else if (item.style === 'strikethrough') {
                  mark.style.backgroundColor = hexToRgba(item.color, $stAlpha);
                  mark.style.textDecoration = 'line-through';
                  mark.style.textDecorationColor = item.color;
                } else {
                  mark.style.backgroundColor = hexToRgba(item.color, $bgAlpha);
                }
                range.surroundContents(mark);
              } catch (e) {}
              return;
            }
          }
        }

        var items = $jsonLiteral;
        for (var j = 0; j < items.length; j++) {
          wrapSnippet(items[j]);
        }
      })();
    """.trimIndent()
  }

  fun buildFindAndScrollJs(query: String): String {
    val qLiteral = JSONObject.quote(query.trim())
    return """
      window.__librixFindAndScroll = function(query) {
        var ns = 'http://www.w3.org/1999/xhtml';
        var old = document.querySelectorAll('mark.librix-search-hit');
        for (var i = 0; i < old.length; i++) {
          var m = old[i];
          var p = m.parentNode;
          if (!p) continue;
          while (m.firstChild) p.insertBefore(m.firstChild, m);
          p.removeChild(m);
          p.normalize();
        }
        var q = String(query || '').trim();
        if (q.length < 2 || !document.body) return;
        var qLower = q.toLowerCase();
        var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
        var node;
        while ((node = walker.nextNode())) {
          var val = node.nodeValue;
          if (!val) continue;
          var pTag = node.parentNode && (node.parentNode.localName || '').toLowerCase();
          if (pTag === 'script' || pTag === 'style') continue;
          var idx = val.toLowerCase().indexOf(qLower);
          if (idx >= 0) {
            try {
              var range = document.createRange();
              range.setStart(node, idx);
              range.setEnd(node, Math.min(idx + q.length, val.length));
              var mark = document.createElementNS(ns, 'mark');
              mark.setAttribute('class', 'librix-search-hit');
              range.surroundContents(mark);
              mark.scrollIntoView({ behavior: 'smooth', block: 'center' });
            } catch (e) {}
            return;
          }
        }
      };
      window.__librixFindAndScroll($qLiteral);
    """.trimIndent()
  }

  fun buildScrollToFragmentJs(fragment: String): String {
    val fLiteral = JSONObject.quote(fragment.trim())
    return """
      (function() {
        var frag = $fLiteral;
        if (!frag) return;
        var el = document.getElementById(frag) || document.getElementsByName(frag)[0];
        if (el && el.scrollIntoView) {
          el.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      })();
    """.trimIndent()
  }

  fun buildClearSelectionJs(): String =
    "(function(){ var s = window.getSelection(); if (s) s.removeAllRanges(); })();"
}
