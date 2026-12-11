// Ask Ramses — Official Web & PWA Client (Synced with Android Edition)
const FIREBASE_CONFIG = {
  apiKey: "AIzaSyAPPUqNMWVB0fR2iNMYaQYZAKXNHuYSDFQ",
  authDomain: "gen-lang-client-0341227885.firebaseapp.com",
  projectId: "gen-lang-client-0341227885",
  storageBucket: "gen-lang-client-0341227885.firebasestorage.app",
  messagingSenderId: "366913479356",
  appId: "1:366913479356:android:6d79a99bd7fefc0a4b66b9"
};
const OAUTH_FIREBASE_CONFIG = {
  apiKey: "AIzaSyB7OAqKAEjlUQ-ucxkdAvL1DfJAJIuwwXM",
  authDomain: "project-27288ba6-433e-4f10-9c9.firebaseapp.com",
  projectId: "project-27288ba6-433e-4f10-9c9",
  storageBucket: "project-27288ba6-433e-4f10-9c9.firebasestorage.app",
  messagingSenderId: "924551835299",
  appId: "1:924551835299:web:b1dfce0b78b7f58ba65916"
};
const FIRESTORE_DB_ID = "ai-studio-android-ramsesai-ec0bc818-1b76-46de-ab39-1b92504efaed";

const STORAGE_KEYS = {
  LANG: "ramses_web_lang",
  THEME: "ramses_web_theme",
  GEM: "ramses_web_gem",
  MODEL: "ramses_web_model",
  VOICE_GENDER: "ramses_web_voice_gender",
  AUTO_SPEAK: "ramses_web_auto_speak",
  WEB_SEARCH: "ramses_web_search",
  NOTIF_ENABLED: "ramses_web_notif_enabled",
  DAILY_WISDOM: "ramses_web_daily_wisdom",
  LAST_WISDOM_DAY: "ramses_web_last_wisdom_day",
  GEMINI_KEY: "ramses_web_gemini_api_key",
  PROXY_URL: "ramses_web_proxy_url",
  CURRENT_SESSION: "ramses_web_current_session_id",
  SESSIONS: "ramses_web_sessions_v1",
  MESSAGES: "ramses_web_messages_v1",
  BOOKMARKS: "ramses_web_bookmarks_v1",
  CUSTOM_BOOKS: "ramses_web_custom_books_v1",
  DEV_CONFIG: "ramses_web_dev_config_v1"
};

const APP_ASSET_BASE = (() => {
  try {
    return new URL("./", import.meta.url).href;
  } catch {
    return "./";
  }
})();

function assetUrl(relPath) {
  const raw = String(relPath || "").trim();
  if (!raw) return "";
  if (/^(https?:|data:|blob:|\/)/i.test(raw)) return raw;
  try {
    return new URL(raw.replace(/^\.?\//, ""), APP_ASSET_BASE).href;
  } catch {
    return raw;
  }
}

const SOLE_RAMSES_MODEL_PATH = assetUrl("models/Ramses.final.glb?v=20261204");
const RAMSES_AVATAR_PATH = assetUrl("icons/ramses-avatar.jpg");

function resolveAvatarUrl() {
  if (typeof window !== "undefined" && typeof window.__RAMSES_AVATAR_B64__ === "string" && window.__RAMSES_AVATAR_B64__.length > 50) {
    return window.__RAMSES_AVATAR_B64__.startsWith("data:")
      ? window.__RAMSES_AVATAR_B64__
      : `data:image/jpeg;base64,${window.__RAMSES_AVATAR_B64__}`;
  }
  const domLogoSrc = typeof document !== "undefined"
    ? document.querySelector(".topbar-brand-logo")?.getAttribute("src")
    : null;
  if (domLogoSrc && (domLogoSrc.startsWith("data:") || domLogoSrc.startsWith("http") || domLogoSrc.startsWith("./"))) {
    return domLogoSrc;
  }
  return RAMSES_AVATAR_PATH;
}

let __modelViewerLoadPromise = null;
function ensureModelViewerDefined() {
  if (typeof customElements !== "undefined" && customElements.get("model-viewer")) {
    return Promise.resolve(true);
  }
  if (__modelViewerLoadPromise) return __modelViewerLoadPromise;
  __modelViewerLoadPromise = import(assetUrl("vendor/model-viewer.min.js"))
    .then(() => true)
    .catch((err) => {
      console.warn("model-viewer module load warning:", err);
      return false;
    });
  return __modelViewerLoadPromise;
}

let __cachedGlbUrl = null;
let __cachedGlbBytes = null;
let __cachedGlbPromise = null;

function base64ToUint8ArrayFast(b64) {
  const clean = String(b64 || "").replace(/\s+/g, "");
  const binStr = atob(clean);
  const bytes = new Uint8Array(binStr.length);
  for (let i = 0; i < binStr.length; i++) {
    bytes[i] = binStr.charCodeAt(i);
  }
  return bytes;
}

async function decompressGzipBase64ToBytes(b64) {
  const clean = String(b64 || "").replace(/\s+/g, "");
  if (!clean) return null;
  if (typeof DecompressionStream !== "undefined") {
    try {
      const resp = await fetch(`data:application/octet-stream;base64,${clean}`);
      if (resp.body) {
        const ds = new DecompressionStream("gzip");
        const outBuf = await new Response(resp.body.pipeThrough(ds)).arrayBuffer();
        return new Uint8Array(outBuf);
      }
    } catch {}
    try {
      const gzBytes = base64ToUint8ArrayFast(clean);
      const ds = new DecompressionStream("gzip");
      const outBuf = await new Response(new Blob([gzBytes]).stream().pipeThrough(ds)).arrayBuffer();
      return new Uint8Array(outBuf);
    } catch {}
  }
  return null;
}

function uint8ArrayToDataUri(bytes, mime = "model/gltf-binary") {
  let bin = "";
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
  }
  return `data:${mime};base64,${btoa(bin)}`;
}

async function resolveModelUrlAsync(defaultPath = SOLE_RAMSES_MODEL_PATH) {
  if (__cachedGlbUrl) return __cachedGlbUrl;
  if (__cachedGlbPromise) return __cachedGlbPromise;

  __cachedGlbPromise = (async () => {
    try {
      const gzScript = typeof document !== "undefined" ? document.getElementById("ramsesGlbGzB64") : null;
      const gzText = gzScript?.textContent?.trim() || "";
      if (gzText.length > 100) {
        const bytes = await decompressGzipBase64ToBytes(gzText);
        if (bytes && bytes.length > 1000) {
          __cachedGlbBytes = bytes;
          try {
            __cachedGlbUrl = URL.createObjectURL(new Blob([bytes], { type: "model/gltf-binary" }));
            return __cachedGlbUrl;
          } catch {
            __cachedGlbUrl = uint8ArrayToDataUri(bytes);
            return __cachedGlbUrl;
          }
        }
      }
      if (typeof window !== "undefined" && typeof window.__RAMSES_GLB_B64__ === "string" && window.__RAMSES_GLB_B64__.length > 100) {
        const bytes = base64ToUint8ArrayFast(window.__RAMSES_GLB_B64__);
        __cachedGlbBytes = bytes;
        try {
          __cachedGlbUrl = URL.createObjectURL(new Blob([bytes], { type: "model/gltf-binary" }));
          return __cachedGlbUrl;
        } catch {
          __cachedGlbUrl = `data:model/gltf-binary;base64,${window.__RAMSES_GLB_B64__}`;
          return __cachedGlbUrl;
        }
      }
    } catch (e) {
      console.warn("Async GLB decode warning:", e);
    }
    return defaultPath;
  })();

  return __cachedGlbPromise;
}

function hasEmbeddedGlbPayload() {
  if (typeof window !== "undefined" && typeof window.__RAMSES_GLB_B64__ === "string" && window.__RAMSES_GLB_B64__.length > 100) {
    return true;
  }
  const gzEl = typeof document !== "undefined" ? document.getElementById("ramsesGlbGzB64") : null;
  return Boolean(gzEl && gzEl.textContent && gzEl.textContent.trim().length > 100);
}

function resolveModelUrl(defaultPath = SOLE_RAMSES_MODEL_PATH) {
  if (__cachedGlbUrl) return __cachedGlbUrl;
  if (hasEmbeddedGlbPayload()) return "";
  return defaultPath;
}

function ensureModelViewerShadowAlignment(mv) {
  if (!mv) return;
  if (mv.getAttribute("dir") !== "ltr") mv.setAttribute("dir", "ltr");
  const root = mv.shadowRoot;
  if (!root) return;
  let styleEl = root.getElementById("ramsesMvCenterFix");
  if (!styleEl) {
    styleEl = document.createElement("style");
    styleEl.id = "ramsesMvCenterFix";
    root.appendChild(styleEl);
  }
  // CRITICAL: Never put display:block!important on :host (breaks .hidden in Gemini mode)
  // and never show the 2D snapshot canvas alongside #webgl-canvas (causes double overlapping Ramses).
  const cssText = [
    ":host{direction:ltr!important;text-align:center!important;}",
    ":host(.hidden),:host([hidden]){display:none!important;visibility:hidden!important;pointer-events:none!important;}",
    ".container{width:100%!important;height:100%!important;direction:ltr!important;}",
    ".userInput{width:100%!important;height:100%!important;}",
    ".slot.canvas{direction:ltr!important;}",
    ".slot.canvas:has(#webgl-canvas) > canvas:not(#webgl-canvas){display:none!important;}",
    "canvas#webgl-canvas{position:absolute!important;inset:0!important;width:100%!important;height:100%!important;left:0!important;right:auto!important;}"
  ].join("");
  if (styleEl.textContent !== cssText) {
    styleEl.textContent = cssText;
  }
}

function syncModelViewerViewport(mv, allowInitialFrame = false) {
  if (!mv) return;
  const runSync = () => {
    ensureModelViewerShadowAlignment(mv);
    if (allowInitialFrame && mv.loaded && !mv.dataset.initialFramed) {
      mv.dataset.initialFramed = "1";
      if (typeof mv.jumpCameraToGoal === "function") mv.jumpCameraToGoal();
    }
  };
  if (typeof requestAnimationFrame === "function") {
    requestAnimationFrame(runSync);
  } else {
    runSync();
  }
}

function attachModelViewerResizeObserver(mv) {
  if (!mv || mv.dataset.resizeObserved || typeof ResizeObserver === "undefined") return;
  mv.dataset.resizeObserved = "1";
  let lastW = 0;
  let lastH = 0;
  let debounceTimer = null;
  const ro = new ResizeObserver((entries) => {
    if (mv.classList.contains("hidden") || mv.classList.contains("live-suspended")) return;
    const rect = entries?.[0]?.contentRect;
    if (!rect || rect.width <= 0 || rect.height <= 0) return;
    const w = Math.round(rect.width);
    const h = Math.round(rect.height);
    if (lastW > 0 && lastH > 0 && Math.abs(w - lastW) < 24 && Math.abs(h - lastH) < 24) return;
    lastW = w;
    lastH = h;
    if (debounceTimer) clearTimeout(debounceTimer);
    debounceTimer = setTimeout(() => {
      ensureModelViewerShadowAlignment(mv);
    }, 160);
  });
  ro.observe(mv);
}

function wakeModelViewer(mv, resolvedSrc, forceAssign = false) {
  if (!mv) return;
  ensureModelViewerShadowAlignment(mv);
  attachModelViewerResizeObserver(mv);
  const isDefined = typeof customElements !== "undefined" && Boolean(customElements.get("model-viewer"));
  if (isDefined && !mv.dataset.srcCleaned && Object.prototype.hasOwnProperty.call(mv, "src")) {
    mv.dataset.srcCleaned = "1";
    try { delete mv.src; } catch {}
  }
  if (resolvedSrc) {
    const curAttr = mv.getAttribute("src") || "";
    const shouldAssign = forceAssign || !curAttr || (resolvedSrc !== SOLE_RAMSES_MODEL_PATH && curAttr !== resolvedSrc);
    if (shouldAssign) {
      mv.setAttribute("src", resolvedSrc);
      if (isDefined) {
        try { mv.src = resolvedSrc; } catch {}
      }
    }
  }
  if (isDefined && mv.loaded) {
    if (typeof mv.dismissPoster === "function") mv.dismissPoster();
    if (forceAssign) {
      if (typeof mv.jumpCameraToGoal === "function") mv.jumpCameraToGoal();
    }
  }
}

function playRamsesAnimation(preferredNames, options = {}) {
  const {
    loop = true,
    fallback = "Idle",
    targetIds = ["ramsesModelViewer", "liveRamsesModelViewer"]
  } = options;
  const candidates = Array.isArray(preferredNames) ? preferredNames : [preferredNames];
  targetIds.forEach((id) => {
    const mv = document.getElementById(id);
    if (!mv || mv.hasAttribute("hidden") || mv.classList.contains("hidden") || mv.classList.contains("live-suspended")) return;
    if (!mv.getAttribute("src")) return;
    const avail = Array.isArray(mv.availableAnimations) ? mv.availableAnimations : [];
    let chosen = null;
    if (avail.length > 0) {
      chosen = candidates.find((name) => name && avail.includes(name))
        || (avail.includes(fallback) ? fallback : avail[0]);
    } else {
      chosen = candidates.find(Boolean) || fallback;
    }
    if (!chosen) return;
    try {
      mv.setAttribute("autoplay", "");
      mv.setAttribute("animation-name", chosen);
      if ("animationName" in mv) mv.animationName = chosen;
      if (typeof mv.play === "function") {
        mv.play({ repetitions: loop ? Infinity : 1 });
      }
    } catch {}
  });
}

function enforceLockedNoZoomNoAutoRotate(mv, isLive = false) {
  if (!mv) return;
  const dist = isLive ? "4.15m" : "4.05m";
  mv.removeAttribute("auto-rotate");
  mv.removeAttribute("auto-rotate-delay");
  mv.removeAttribute("rotation-per-second");
  mv.removeAttribute("bounds");
  mv.setAttribute("disable-zoom", "");
  mv.setAttribute("disable-pan", "");
  mv.setAttribute("touch-action", "pan-y");
  mv.setAttribute("camera-target", "0m 0.925m 0m");
  mv.setAttribute("field-of-view", "24deg");
  mv.setAttribute("min-field-of-view", "24deg");
  mv.setAttribute("max-field-of-view", "24deg");
  mv.setAttribute("min-camera-orbit", `auto 78deg ${dist}`);
  mv.setAttribute("max-camera-orbit", `auto 88deg ${dist}`);
}

function resumeModelViewerAnimation(mv, isLive = false) {
  if (!mv || mv.hasAttribute("hidden") || mv.classList.contains("hidden") || mv.classList.contains("live-suspended")) return;
  if (!mv.loaded || !mv.getAttribute("src")) return;
  const curName = mv.getAttribute("animation-name") || "Idle_Normal";
  const avail = Array.isArray(mv.availableAnimations) ? mv.availableAnimations : [];
  const chosen = avail.includes(curName)
    ? curName
    : (avail.includes("Idle_Normal") ? "Idle_Normal" : (avail.includes("Idle") ? "Idle" : avail[0]));
  if (chosen) {
    try {
      mv.setAttribute("autoplay", "");
      mv.setAttribute("animation-name", chosen);
      if ("animationName" in mv) mv.animationName = chosen;
    } catch {}
  }
  try {
    if (typeof mv.play === "function" && (mv.paused !== false || !mv.currentTime)) {
      mv.play({ repetitions: Infinity });
    }
  } catch {}
}

function setupModelViewerStage() {
  const syncResolved = resolveModelUrl(SOLE_RAMSES_MODEL_PATH);
  const assignToPrimaryViewer = (srcUrl) => {
    if (!srcUrl) return;
    const mv = document.getElementById("ramsesModelViewer");
    if (mv) wakeModelViewer(mv, srcUrl);
  };

  // Only initialize the visible main viewer at startup; liveRamsesModelViewer lazy-loads when Live opens
  // to avoid duplicate WebGL GPU memory and multipleScenesVisible blitting on mobile Safari.
  ["ramsesModelViewer", "liveRamsesModelViewer"].forEach((id) => {
    const mv = document.getElementById(id);
    if (!mv) return;
    const isLive = id === "liveRamsesModelViewer";
    enforceLockedNoZoomNoAutoRotate(mv, isLive);
    if (!isLive && syncResolved) wakeModelViewer(mv, syncResolved);

    if (!mv.dataset.stageEventsBound) {
      mv.dataset.stageEventsBound = "true";
      mv.addEventListener("load", () => {
        enforceLockedNoZoomNoAutoRotate(mv, isLive);
        mv.setAttribute("camera-orbit", isLive ? "0deg 84deg 4.15m" : "0deg 84deg 4.05m");
        ensureModelViewerShadowAlignment(mv);
        if (typeof mv.dismissPoster === "function") mv.dismissPoster();
        if (!mv.dataset.initialFramed) {
          mv.dataset.initialFramed = "1";
          if (typeof mv.jumpCameraToGoal === "function") mv.jumpCameraToGoal();
        }
        if (!mv.classList.contains("hidden") && !mv.classList.contains("live-suspended")) {
          playRamsesAnimation(
            isLive
              ? ["Idle_Normal", "Idle", "Listen_Attentive"]
              : ["Idle_Normal", "Idle", "Idle_Relaxed"],
            { loop: true, targetIds: [id] }
          );
        } else if (typeof mv.pause === "function") {
          try { mv.pause(); } catch {}
        }
        if (typeof window.__refreshDesktopDrawer === "function") {
          window.__refreshDesktopDrawer();
        }
      });
      mv.addEventListener("finished", () => {
        if (!mv.classList.contains("hidden") && !mv.classList.contains("live-suspended")) {
          try {
            if (typeof mv.play === "function") mv.play({ repetitions: Infinity });
          } catch {}
        }
      });
      mv.addEventListener("error", () => {
        if (!mv.dataset.triedDataFallback) {
          if (__cachedGlbBytes) {
            mv.dataset.triedDataFallback = "1";
            const dataUri = uint8ArrayToDataUri(__cachedGlbBytes);
            __cachedGlbUrl = dataUri;
            wakeModelViewer(mv, dataUri, true);
            return;
          }
          if (typeof window !== "undefined" && typeof window.__RAMSES_GLB_B64__ === "string" && window.__RAMSES_GLB_B64__.length > 100) {
            mv.dataset.triedDataFallback = "1";
            const dataUri = `data:model/gltf-binary;base64,${window.__RAMSES_GLB_B64__}`;
            wakeModelViewer(mv, dataUri, true);
            return;
          }
        }
        if (id === "ramsesModelViewer") {
          setAvatarStatus(state.lang === "ar" ? "وضع البوستر ثلاثي الأبعاد" : "3D Poster Mode");
        }
      });
    }

    if (!isLive && !mv.classList.contains("hidden") && typeof customElements !== "undefined" && typeof customElements.whenDefined === "function" && !mv.dataset.upgradeHooked) {
      mv.dataset.upgradeHooked = "1";
      customElements.whenDefined("model-viewer").then(async () => {
        const asyncUrl = await resolveModelUrlAsync(SOLE_RAMSES_MODEL_PATH);
        requestAnimationFrame(() => {
          enforceLockedNoZoomNoAutoRotate(mv, false);
          if (!mv.getAttribute("src")) {
            wakeModelViewer(mv, asyncUrl, false);
          } else if (asyncUrl !== mv.getAttribute("src") && asyncUrl !== SOLE_RAMSES_MODEL_PATH) {
            wakeModelViewer(mv, asyncUrl, false);
          }
          resumeModelViewerAnimation(mv, false);
        });
      }).catch(() => {});
    }
  });

  if (hasEmbeddedGlbPayload()) {
    resolveModelUrlAsync(SOLE_RAMSES_MODEL_PATH).then((url) => {
      assignToPrimaryViewer(url);
    }).catch(() => {});
  }

  if (typeof window !== "undefined" && !window.__ramsesAnimWatchdog) {
    window.__ramsesAnimWatchdog = setInterval(() => {
      if (typeof document !== "undefined" && document.visibilityState === "hidden") return;
      ["ramsesModelViewer", "liveRamsesModelViewer"].forEach((id) => {
        const mv = document.getElementById(id);
        if (!mv || !mv.loaded || mv.paused !== true || mv.classList.contains("hidden") || mv.classList.contains("live-suspended")) return;
        const rect = typeof mv.getBoundingClientRect === "function" ? mv.getBoundingClientRect() : null;
        if (rect && (rect.width <= 0 || rect.height <= 0)) return;
        resumeModelViewerAnimation(mv, id === "liveRamsesModelViewer");
      });
    }, 2500);
  }
  if (typeof document !== "undefined" && !document.body?.dataset?.ramsesVisBound) {
    if (document.body) document.body.dataset.ramsesVisBound = "1";
    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "visible") {
        resumeModelViewerAnimation(document.getElementById("ramsesModelViewer"), false);
        resumeModelViewerAnimation(document.getElementById("liveRamsesModelViewer"), true);
      }
    });
  }
}

const QUIZ_BANK = [
  {
    catAr: "العمارة والفلك", catEn: "Architecture & Astronomy",
    qAr: "في أي يومين تتعامد الشمس على وجه الملك رمسيس الثاني بمعبد أبو سمبل؟",
    qEn: "On which two dates does sunlight illuminate King Ramses II's face at Abu Simbel?",
    optsAr: ["22 فبراير و22 أكتوبر", "1 يناير و1 يوليو", "21 مارس و23 سبتمبر", "15 مايو و15 نوفمبر"],
    optsEn: ["Feb 22 & Oct 22", "Jan 1 & Jul 1", "Mar 21 & Sep 23", "May 15 & Nov 15"],
    correct: 0,
    expAr: "تتعامد الشمس على قدس الأقداس يوم 22 فبراير و22 أكتوبر بدقة فلكية مذهلة.",
    expEn: "Sunlight aligns with the inner sanctuary every February 22 and October 22."
  },
  {
    catAr: "الدبلوماسية والتاريخ", catEn: "Diplomacy & History",
    qAr: "مع أي مملكة أبرم رمسيس الثاني أول معاهدة سلام مكتوبة في التاريخ؟",
    qEn: "With which empire did Ramses II sign humanity's oldest recorded peace treaty?",
    optsAr: ["مملكة الحيثيين (خاتوسيلي الثالث)", "مملكة بابل", "الإمبراطورية الآشورية", "مملكة ليديا"],
    optsEn: ["The Hittite Empire (Hattusili III)", "Babylon", "Assyria", "Lydia"],
    correct: 0,
    expAr: "وُقعت المعاهدة عام 1259 ق.م بعد معركة قادش ونُقشت بالهيروغليفية والمسمارية.",
    expEn: "Signed in 1259 BCE after Kadesh in both Egyptian hieroglyphs and Akkadian cuneiform."
  },
  {
    catAr: "المدن والعواصم", catEn: "Royal Capitals",
    qAr: "ما اسم العاصمة الملكية التي أسسها رمسيس الثاني في شرق الدلتا؟",
    qEn: "What was the grand Nile Delta capital founded by Ramses II?",
    optsAr: ["بر-رعمسيس", "أخيتاتون", "منف", "نخب"],
    optsEn: ["Pi-Ramesses", "Akhetaten", "Memphis", "Nekheb"],
    correct: 0,
    expAr: "بر-رعمسيس في قنتير بالشرقية كانت عاصمة إدارية وعسكرية مزدهرة.",
    expEn: "Pi-Ramesses ('House of Ramses') served as his radiant diplomatic & military capital."
  },
  {
    catAr: "العائلة الملكية", catEn: "Royal Court",
    qAr: "من هي الملكة التي خصّص لها رمسيس الثاني المعبد الصغير في أبو سمبل؟",
    qEn: "Which Great Royal Wife did Ramses II honor with the Small Temple at Abu Simbel?",
    optsAr: ["الملكة نفرتاري", "الملكة حتشبسوت", "الملكة تيي", "الملكة نفرتيتي"],
    optsEn: ["Queen Nefertari", "Queen Hatshepsut", "Queen Tiye", "Queen Nefertiti"],
    correct: 0,
    expAr: "نُقش على واجهته: «التي تشرق الشمس من أجلها» تخليداً لمحبة نفرتاري.",
    expEn: "Inscribed 'for whom the sun shines' in honor of Queen Nefertari."
  },
  {
    catAr: "المعابد والآثار", catEn: "Temples & Monuments",
    qAr: "كم عموداً يضم بهو الأعمدة الكبرى في معبد الكرنك؟",
    qEn: "How many colossal columns fill the Great Hypostyle Hall at Karnak?",
    optsAr: ["134 عموداً", "42 عموداً", "70 عموداً", "200 عمود"],
    optsEn: ["134 columns", "42 columns", "70 columns", "200 columns"],
    correct: 0,
    expAr: "يضم البهو الشهير 134 عموداً حجرياً عملاقاً أتمّ رمسيس الثاني معظم نقوشه.",
    expEn: "Karnak's Great Hypostyle Hall houses 134 monumental papyrus stone columns."
  }
];

const WISDOMS_AR = [
  "«الحكمة ليست في كثرة الكلام، بل في بناء أثرٍ يخلّده الزمن كما خُلِّدت معابد أبو سمبل.»",
  "«معاهدة قادش عام 1259 ق.م كانت أول ميثاق سلام مكتوب في التاريخ البشري.»",
  "«تتعامد الشمس على قدس أقداس أبو سمبل مرتين كل عام: 22 فبراير و22 أكتوبر.»",
  "«في بر-رعمسيس، اجتمعت الفنون والعلوم لتصنع عاصمة تليق بحضارة السبعة آلاف عام.»"
];

const WISDOMS_EN = [
  "\"True legacy is carved not in haste, but in precision and vision—just as Abu Simbel greets the sun.\"",
  "\"The Treaty of Kadesh (1259 BCE) stands as humanity's earliest recorded peace accord.\"",
  "\"Sunlight enters Abu Simbel's sanctuary twice every year on February 22 and October 22.\""
];

const I18N = {
  ar: {
    appName: "اسأل رمسيس",
    brandTagline: "Ask Ramses • الذكاء الملكي",
    controlCenter: "مركز التحكم والإعدادات",
    controlCenterShort: "مركز التحكم",
    newChat: "محادثة جديدة",
    chatHistory: "سجل المحادثات",
    assistantMode: "الشخصية النشطة",
    askRamsesGem: "اسأل رمسيس",
    toolsSection: "الأدوات والمكتبة",
    soleMonarchLabel: "الملك رمسيس الثاني",
    axisLockHint: "↔ دوران أفقي",
    knowledgeTitle: "مكتبة الكتب والـ RAG",
    quizTitle: "اختبار رمسيس الفرعوني",
    quizSub: "تحديات تفاعلية ورتب ملكية",
    bookmarksTitle: "المحفوظات الملكية",
    exportChat: "تصدير / طباعة المحادثة PDF",
    exportChatSub: "حفظ المحادثة الحالية كاملة",
    devStudioTitle: "تطوير البرنامج (Dev Studio)",
    devStudioSub: "ضبط البحث العميق والمظهر والأوامر",
    settingsSection: "إعدادات التطبيق والويب",
    glassThemeLabel: "المظهر الزجاجي",
    webSearchLabel: "دعم المعرفة الحية",
    webSearchSub: "بحث معزز مع مراجع الكتب",
    autoSpeakLabel: "النطق التلقائي للردود",
    autoSpeakSub: "قراءة ردود رمسيس بالصوت",
    voiceMale: "صوت رجل",
    voiceFemale: "صوت امرأة",
    notificationsPermsTitle: "الإشعارات والصلاحيات المطلوبة",
    smartAlertsLabel: "تنبيهات رمسيس الذكية",
    smartAlertsSub: "إشعار عند اكتمال الردود في الخلفية",
    dailyWisdomLabel: "حكمة اليوم الفرعونية",
    dailyWisdomSub: "تنبيه بحكمة يومية عند فتح الموقع",
    testNotifBtn: "تجربة إشعار فوري الآن",
    permNotif: "إذن الإشعارات",
    permMic: "إذن الميكروفون",
    permStorage: "التخزين المحلي (PWA)",
    recentChats: "أحدث المحادثات",
    clearAll: "مسح الكل",
    geminiHeroSub: "مساعد ذكاء اصطناعي عام للبرمجة، الكتابة، والبحث السريع والعميق",
    starterGreeting: "تحدث أو اكتب لرمسيس لمساعدتك، أو ابدأ بسؤال:",
    deepResearchActive: "وضع البحث العميق (أولوية الكتب)",
    imageAttached: "صورة مرفقة للتحليل",
    inputPlaceholder: "اسأل رمسيس عن أي شيء...",
    plusMenuTitle: "إضافات رمسيس المتقدمة",
    deepResearchOptTitle: "بحث عميق شامل (Deep Research)",
    deepResearchOptDesc: "أولوية الكتب الأثرية والملفات المرفوعة + تقارير وجداول مقارنة",
    attachImageOptTitle: "إرفاق صورة للتحليل البصري",
    attachImageOptDesc: "تحليل الآثار أو النقوش أو الصور بالذكاء الاصطناعي",
    uploadBookOptTitle: "إضافة كتاب / ملف لـ RAG",
    uploadBookOptDesc: "استيعاب ملفات الكتب والمستندات محلياً لاستخدامها في البحث",
    selectModelTitle: "اختر محرك الذكاء",
    modelHydrogenDesc: "نموذج الجيل الرابع الفائق للتحليل العميق، الرؤية البصرية، والسرعة العالية",
    modelFastDesc: "استجابة فائقة السرعة للمحادثات اليومية والحية",
    modelDeepDesc: "تفكير أعمق للتحليل التاريخي والبحث العميق والبرمجة",
    modelStableDesc: "نسخة قياسية مستقرة عالية الموثوقية",
    accountModalTitle: "الحساب ومفتاح Google AI Studio",
    autoAiActiveTitle: "1.5M توكن يومياً من حسابك الشخصي مجاناً",
    autoAiActiveDesc: "كل ضيف يستخدم حصته الشخصية من Google AI Studio.",
    personalKeySectionLabel: "مفتاح Google AI Studio الشخصي",
    openAiStudioBtn: "🔗 1. إنشاء مفتاح (AI Studio)",
    autoPasteKeyBtn: "📋 2. لصق وتفعيل فوري",
    saveKeyBtn: "💾 حفظ",
    clearKeyBtn: "🗑️",
    googleOAuthSignInBtn: "☁️ دخول Google",
    cloudProfileLabel: "مزامنة السحابة",
    guestStatus: "مزامنة السحابة (اختياري عبر Google)",
    signOutBtn: "خروج",
    royalHistoryTitle: "سجل المحادثات الملكي",
    knowledgeHubTitle: "مكتبة الكتب الأثرية والـ RAG (18+ كتاباً)",
    addCustomBookBtn: "＋ رفع كتاب أو ملف نصي / PDF",
    quizModalTitle: "مسابقة رمسيس الفرعونية",
    bookmarksModalTitle: "المحفوظات والاقتباسات الملكية",
    devStudioModalTitle: "استوديو التطوير الذاتي (AI Dev Studio)",
    bookWeightLabel: "أولوية الكتب في البحث العميق",
    maxChunksLabel: "عدد المقاطع المسترجعة",
    blueIntensityLabel: "شدة اللون الأزرق لوضع Gemini",
    customDirectiveLabel: "توجيه إضافي دائم لشخصية الذكاء الاصطناعي",
    saveDevSettings: "حفظ وتطبيق فوري",
    resetDevSettings: "استعادة الافتراضي",
    toggleStageBtn: "العرض 3D",
    resetCamBtn: "إعادة ضبط",
    liveVoiceTitle: "مكالمة صوتية حية (Gemini Live)",
    liveEndBtn: "إنهاء المكالمة",
    deepResearchBtnShort: "بحث عميق",
    uploadImgShort: "رفع صورة",
    stage3dLabel: "العرض 3D",
    stage3dSub: "إظهار المجسم",
    guestOneTapBtn: "أضف مفتاحك المجاني (1.5M توكن)",
    widgetsOpenBtn: "ويدجتس تفاعلية (6)",
    widgetsTitle: "ويدجتس تفاعلية",
    widgetsSub: "6 لوحات حية",
    widgetsModalTitle: "🧩 مركز الويدجتس التفاعلية (Ask Ramses)",
    wOauthTitle: "🔑 مفتاح Gemini الشخصي (1.5M/يوم)",
    wDeepResearchBtn: "🔬 بحث عميق",
    wQuizTitle: "🏛️ مسابقة رمسيس الحية",
    wNextBtn: "التالي ↻",
    wAskTitle: "⚡ سؤال سريع وصوت حي",
    wAskNowBtn: "🚀 اسأل الآن",
    wWisdomTitle: "📜 حكمة اليوم والصوت الملكي",
    wNextWisdomBtn: "حكمة أخرى ↻",
    wSpeakBtn: "🔊 استمع",
    wExplainBtn: "✨ اشرحها",
    wDeckTitle: "🎛️ لوحة تحكم الذكاء",
    wTimerTitle: "⏱️ مؤقت التركيز والمكتبة"
  },
  en: {
    appName: "Ask Ramses",
    brandTagline: "اسأل رمسيس • Royal AI",
    controlCenter: "Control Center & Settings",
    controlCenterShort: "Controls",
    newChat: "New Chat",
    chatHistory: "Chat History",
    assistantMode: "Active Persona",
    askRamsesGem: "Ask Ramses",
    toolsSection: "Tools & Library",
    soleMonarchLabel: "King Ramses II",
    axisLockHint: "↔ Horizontal Orbit",
    knowledgeTitle: "Book & RAG Library",
    quizTitle: "Pharaonic Quiz",
    quizSub: "Interactive trivia & royal ranks",
    bookmarksTitle: "Royal Bookmarks",
    exportChat: "Export / Print Chat PDF",
    exportChatSub: "Save full current conversation",
    devStudioTitle: "AI Dev Studio",
    devStudioSub: "Tune Deep Research, theme & directives",
    settingsSection: "App & Web Settings",
    glassThemeLabel: "Liquid Glass Theme",
    webSearchLabel: "Live Knowledge Support",
    webSearchSub: "Enhanced replies with book citations",
    autoSpeakLabel: "Auto-Speak Replies",
    autoSpeakSub: "Read Ramses replies aloud",
    voiceMale: "Male Voice",
    voiceFemale: "Female Voice",
    notificationsPermsTitle: "Notifications & Permissions",
    smartAlertsLabel: "Smart Response Alerts",
    smartAlertsSub: "Notify when background replies finish",
    dailyWisdomLabel: "Daily Pharaoh Wisdom",
    dailyWisdomSub: "Daily wisdom alert on visit",
    testNotifBtn: "Send Instant Test Notification",
    permNotif: "Notifications Permission",
    permMic: "Microphone Permission",
    permStorage: "Local Storage (PWA)",
    recentChats: "Recent Conversations",
    clearAll: "Clear All",
    geminiHeroSub: "General AI companion for coding, writing, fast & deep research",
    starterGreeting: "Speak or type to ask Ramses, or start with a prompt:",
    deepResearchActive: "Deep Research Active (Book-First)",
    imageAttached: "Image attached for vision analysis",
    inputPlaceholder: "Ask Ramses anything...",
    plusMenuTitle: "Ramses Plus Actions",
    deepResearchOptTitle: "Deep Research",
    deepResearchOptDesc: "Book-first multi-volume synthesis with comparison tables",
    attachImageOptTitle: "Attach Image for Vision",
    attachImageOptDesc: "Analyze artifacts, inscriptions, or photos with AI",
    uploadBookOptTitle: "Upload Book / Doc to RAG",
    uploadBookOptDesc: "Ingest local TXT/MD/PDF files into searchable knowledge",
    selectModelTitle: "Select AI Model",
    modelHydrogenDesc: "Next-gen flagship model for deep reasoning, multimodal vision & speed",
    modelFastDesc: "Ultra-fast responses for daily & live conversation",
    modelDeepDesc: "Deeper reasoning for history, Deep Research & code",
    modelStableDesc: "Reliable standard stable model",
    accountModalTitle: "Account & Google AI Studio Key",
    autoAiActiveTitle: "1.5M Free Daily Tokens on Your Own Account",
    autoAiActiveDesc: "Each guest uses their own personal Google AI Studio quota.",
    personalKeySectionLabel: "Personal AI Studio Key",
    openAiStudioBtn: "🔗 1. Get Key (AI Studio)",
    autoPasteKeyBtn: "📋 2. Auto-Paste",
    saveKeyBtn: "💾 Save",
    clearKeyBtn: "🗑️",
    googleOAuthSignInBtn: "☁️ Google Sync",
    cloudProfileLabel: "Cloud Sync",
    guestStatus: "Optional Google Cloud Sync",
    signOutBtn: "Out",
    royalHistoryTitle: "Royal Chat History",
    knowledgeHubTitle: "Egyptology & RAG Library (18+ Books)",
    addCustomBookBtn: "＋ Upload Book / TXT / PDF",
    quizModalTitle: "Pharaonic Royal Quiz",
    bookmarksModalTitle: "Saved Royal Bookmarks",
    devStudioModalTitle: "In-App AI Dev Studio",
    bookWeightLabel: "Book-First Priority Weight",
    maxChunksLabel: "Retrieved Passages Cap",
    blueIntensityLabel: "Gemini Blue Accent Intensity",
    customDirectiveLabel: "Persistent AI System Directive",
    saveDevSettings: "Save & Apply Now",
    resetDevSettings: "Reset Defaults",
    toggleStageBtn: "3D Stage",
    resetCamBtn: "Reset View",
    liveVoiceTitle: "Gemini Live Voice Call",
    liveEndBtn: "End Call",
    deepResearchBtnShort: "Deep Research",
    uploadImgShort: "Upload Image",
    stage3dLabel: "3D Stage",
    stage3dSub: "Show 3D model",
    guestOneTapBtn: "Add Free Personal Key (1.5M/day)",
    widgetsOpenBtn: "Interactive Widgets (6)",
    widgetsTitle: "Interactive Widgets",
    widgetsSub: "6 live panels",
    widgetsModalTitle: "🧩 Interactive Widgets Center (Ask Ramses)",
    wOauthTitle: "🔑 Personal Gemini Key (1.5M/day)",
    wDeepResearchBtn: "🔬 Deep Research",
    wQuizTitle: "🏛️ Live Pharaonic Quiz",
    wNextBtn: "Next ↻",
    wAskTitle: "⚡ Quick Ask & Live Voice",
    wAskNowBtn: "🚀 Ask Now",
    wWisdomTitle: "📜 Royal Wisdom & Voice",
    wNextWisdomBtn: "Another ↻",
    wSpeakBtn: "🔊 Speak",
    wExplainBtn: "✨ Explain",
    wDeckTitle: "🎛️ AI Live Control Deck",
    wTimerTitle: "⏱️ Focus Timer & Library"
  }
};

const STARTERS = {
  ar: [
    "من أنت يا رمسيس العظيم؟ حدثني عن تمثالك في المتحف الكبير",
    "حدثني عن معبد أبو سمبل ومعجزة تعامد الشمس",
    "ما سر معركة قادش وأول معاهدة سلام في التاريخ؟",
    "اعمل مقارنة مفصلة بين أبو سمبل ومعبد الرامسيوم بالجدول"
  ],
  en: [
    "Who are you, Great Ramses? Tell me about your GEM colossus",
    "Explain the solar alignment miracle at Abu Simbel",
    "What happened at the Battle of Kadesh & the first peace treaty?",
    "Compare Abu Simbel and the Ramesseum in a table"
  ]
};

const DEFAULT_DEV_CONFIG = {
  deepResearchBookWeightPercent: 85,
  deepResearchMaxChunks: 24,
  blueIntensity: 85,
  customDirective: ""
};

function safeGetStorage(key, fallback = null) {
  try {
    const v = localStorage.getItem(key);
    return v === null ? fallback : v;
  } catch {
    return fallback;
  }
}

function safeSetStorage(key, val) {
  try {
    localStorage.setItem(key, val);
  } catch {}
}

function safeRemoveStorage(key) {
  try {
    localStorage.removeItem(key);
  } catch {}
}

const state = {
  lang: safeGetStorage(STORAGE_KEYS.LANG, "ar"),
  theme: safeGetStorage(STORAGE_KEYS.THEME, "dark"),
  gem: safeGetStorage(STORAGE_KEYS.GEM, "RAMSES"),
  model: safeGetStorage(STORAGE_KEYS.MODEL, "gemini-3.1-flash-lite"),
  voiceGender: safeGetStorage(STORAGE_KEYS.VOICE_GENDER, "MALE"),
  autoSpeak: safeGetStorage(STORAGE_KEYS.AUTO_SPEAK) === "true",
  webSearch: safeGetStorage(STORAGE_KEYS.WEB_SEARCH) !== "false",
  notifEnabled: safeGetStorage(STORAGE_KEYS.NOTIF_ENABLED) !== "false",
  dailyWisdom: safeGetStorage(STORAGE_KEYS.DAILY_WISDOM) === "true",
  devConfig: loadJson(STORAGE_KEYS.DEV_CONFIG, { ...DEFAULT_DEV_CONFIG }),
  sessions: loadJson(STORAGE_KEYS.SESSIONS, []),
  messagesBySession: loadJson(STORAGE_KEYS.MESSAGES, {}),
  bookmarks: loadJson(STORAGE_KEYS.BOOKMARKS, []),
  customBooks: loadJson(STORAGE_KEYS.CUSTOM_BOOKS, []),
  bundledBooks: [],
  currentSessionId: null,
  deepResearchMode: false,
  attachedImageDataUrl: null,
  attachedImageMime: null,
  isGenerating: false,
  quizState: null,
  firebaseUser: null,
  firebaseHandles: null,
  geminiApiKey: safeGetStorage(STORAGE_KEYS.GEMINI_KEY, ""),
  pendingGuestPrompt: null,
  widgetState: {
    promptIdx: 0,
    wisdomIdx: 0,
    quizIdx: 0,
    quizScore: 0,
    quizAnswered: false,
    quizSelected: -1,
    timerIsFocus: true,
    timerSecs: 25 * 60,
    timerRunning: false,
    timerHandle: null
  },
  deferredInstallPrompt: null,
  micPermissionState: "prompt"
};

function loadJson(key, fallback) {
  try {
    const raw = safeGetStorage(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function saveJson(key, val) {
  try {
    safeSetStorage(key, JSON.stringify(val));
  } catch (err) {
    console.warn("Storage quota warning:", err);
  }
}

function uid(prefix = "id") {
  return `${prefix}_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
}

// =========================================================================
// Startup Initialization & Resuming Last Non-Empty Conversation
// =========================================================================
async function init() {
  safeRemoveStorage(STORAGE_KEYS.PROXY_URL);
  if (/^gemini-(1\.5|2\.0)/i.test(String(state.model || ""))) {
    state.model = "gemini-2.5-flash";
    safeSetStorage(STORAGE_KEYS.MODEL, state.model);
  }
  state.geminiApiKey = extractGeminiApiKey(safeGetStorage(STORAGE_KEYS.GEMINI_KEY, "")) || "";
  try {
    resolveStartupSession();
    applyThemeAndLanguage();
    bindUI();
    renderAll();
  } catch (e) {
    console.error("UI initialization warning:", e);
  }
  registerServiceWorker();
  checkPermissionsStatus().catch(() => {});
  maybeTriggerDailyWisdomOnVisit();
  initFirebaseWebOptional();

  const scheduleHeavyAssets = () => {
    ensureModelViewerDefined().finally(() => {
      setupModelViewerStage();
    });
    loadBundledRagBooks();
  };
  if (typeof requestIdleCallback === "function") {
    requestIdleCallback(scheduleHeavyAssets, { timeout: 600 });
  } else {
    setTimeout(scheduleHeavyAssets, 80);
  }
}

function resolveStartupSession() {
  const savedId = safeGetStorage(STORAGE_KEYS.CURRENT_SESSION);
  const hasMsgs = (id) => (state.messagesBySession[id] || []).length > 0;

  if (savedId && state.sessions.some((s) => s.id === savedId) && hasMsgs(savedId)) {
    state.currentSessionId = savedId;
    return;
  }
  const sorted = [...state.sessions].sort((a, b) => {
    if (Boolean(b.isPinned) !== Boolean(a.isPinned)) return b.isPinned ? 1 : -1;
    return (b.updatedAt || 0) - (a.updatedAt || 0);
  });
  const nonEmpty = sorted.find((s) => hasMsgs(s.id));
  if (nonEmpty) {
    state.currentSessionId = nonEmpty.id;
    safeSetStorage(STORAGE_KEYS.CURRENT_SESSION, nonEmpty.id);
    return;
  }
  if (savedId && state.sessions.some((s) => s.id === savedId)) {
    state.currentSessionId = savedId;
    return;
  }
  createNewSession(false);
}

function createNewSession(switchToIt = true) {
  const id = uid("sess");
  const now = Date.now();
  const title = state.lang === "ar" ? "محادثة جديدة" : "New Chat";
  const sess = { id, title, createdAt: now, updatedAt: now, isPinned: false };
  state.sessions.unshift(sess);
  state.messagesBySession[id] = [];
  saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
  saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
  if (switchToIt) {
    state.currentSessionId = id;
    safeSetStorage(STORAGE_KEYS.CURRENT_SESSION, id);
    renderAll();
  }
}

function selectSession(sessionId) {
  if (!sessionId || state.currentSessionId === sessionId) return;
  state.currentSessionId = sessionId;
  safeSetStorage(STORAGE_KEYS.CURRENT_SESSION, sessionId);
  renderAll();
  closeDrawer();
  closeAllModals();
}

// =========================================================================
// Bundled 18-Book Gzip RAG Archive + Custom Uploaded Books
// =========================================================================
function prepareBundleIndexes(bundle) {
  if (!bundle || !Array.isArray(bundle.chunks)) return bundle;
  const bookTitle = bundle.book?.title || "";
  for (const chunk of bundle.chunks) {
    if (!chunk._normHay) {
      chunk._normHay = normalizeText(
        `${bookTitle} ${chunk.folderTitle || ""} ${chunk.title || ""} ${(chunk.keywords || []).join(" ")} ${chunk.content || ""}`
      );
    }
  }
  return bundle;
}

async function loadBundledRagBooks() {
  try {
    let jsonObj = null;
    const ragEl = typeof document !== "undefined" ? document.getElementById("ramsesRagGzB64") : null;
    const ragTagB64 = ragEl?.textContent?.trim() || "";
    const embeddedRag = ragTagB64.length > 50
      ? ragTagB64
      : (typeof window !== "undefined" && typeof window.__RAMSES_RAG_B64__ === "string" ? window.__RAMSES_RAG_B64__ : "");

    if (embeddedRag.length > 50) {
      const bytes = await decompressGzipBase64ToBytes(embeddedRag);
      if (bytes) {
        jsonObj = JSON.parse(new TextDecoder("utf-8").decode(bytes));
      }
    }
    if (!jsonObj) {
      const res = await fetch(assetUrl("rag/ramses_5books_rag.pack"));
      if (!res.ok) return;
      if ("DecompressionStream" in window && res.body) {
        const ds = new DecompressionStream("gzip");
        const decompressedStream = res.body.pipeThrough(ds);
        const text = await new Response(decompressedStream).text();
        jsonObj = JSON.parse(text);
      }
    }
    if (jsonObj && Array.isArray(jsonObj.books)) {
      state.bundledBooks = jsonObj.books.map(prepareBundleIndexes);
      state.customBooks = (state.customBooks || []).map(prepareBundleIndexes);
      updateBooksCountLabel();
    }
  } catch (e) {
    console.warn("Bundled RAG load skipped:", e);
  }
}

function normalizeText(str) {
  return String(str || "")
    .toLowerCase()
    .replace(/[\u064B-\u065F\u0670]/g, "")
    .replace(/[أإآ]/g, "ا")
    .replace(/ى/g, "ي")
    .replace(/ة/g, "ه");
}

const QUERY_STOP_WORDS = new Set([
  "من", "في", "على", "الى", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "تلك",
  "اللي", "التي", "الذي", "ايه", "إيه", "يا", "هل", "كيف", "ما", "ماذا", "لماذا",
  "متى", "أين", "اين", "كان", "يكون", "او", "أو", "ثم", "بين", "كل", "انا", "أنا",
  "انت", "أنت", "هو", "هي", "هم", "نحن", "لك", "لي", "له", "لها", "فيه", "فيها",
  "the", "and", "for", "with", "that", "this", "from", "what", "when", "where",
  "who", "why", "how", "are", "you", "your", "can", "could", "tell", "about"
]);

function tokenizeQuery(q) {
  return normalizeText(q)
    .split(/[^a-z0-9\u0600-\u06FF]+/)
    .filter((w) => w.length >= 2 && !QUERY_STOP_WORDS.has(w));
}

function retrieveBookPassages(query, maxPassages = 16, perBookCap = 5) {
  const tokens = tokenizeQuery(query);
  if (tokens.length === 0) return [];
  const allBundles = [...state.customBooks, ...state.bundledBooks];
  const scored = [];

  for (const bundle of allBundles) {
    const book = bundle.book || {};
    const chunks = bundle.chunks || [];
    const isUserBook = Boolean(bundle.isUserBook);
    for (const chunk of chunks) {
      const hay = chunk._normHay || normalizeText(
        `${book.title || ""} ${chunk.folderTitle || ""} ${chunk.title || ""} ${(chunk.keywords || []).join(" ")} ${chunk.content || ""}`
      );
      chunk._normHay = hay;
      let score = isUserBook ? 2.5 : 0;
      for (let i = 0; i < tokens.length; i++) {
        const tok = tokens[i];
        if (hay.includes(tok)) {
          score += tok.length >= 4 ? 2.4 : 1.3;
        }
      }
      if (score >= 2.2) {
        scored.push({
          score,
          bookId: book.bookId || chunk.bookId || "book",
          bookTitle: book.title || chunk.bookTitle || "Reference",
          pageRange: chunk.pageRange || "ص 1",
          title: chunk.title || chunk.folderTitle || "",
          content: chunk.content || "",
          isUserBook
        });
      }
    }
  }

  scored.sort((a, b) => b.score - a.score);
  const perBookCount = {};
  const balanced = [];
  for (const hit of scored) {
    const count = perBookCount[hit.bookId] || 0;
    if (count < perBookCap) {
      perBookCount[hit.bookId] = count + 1;
      balanced.push(hit);
      if (balanced.length >= maxPassages) break;
    }
  }
  return balanced;
}

function autoResizeChatInput() {
  const el = document.getElementById("chatInput");
  if (!el) return;
  el.style.height = "auto";
  const next = Math.min(120, Math.max(28, el.scrollHeight || 28));
  el.style.height = `${next}px`;
}

// =========================================================================
// Live Internet Image Search (Tutankhamun, Any Person, Monument, or Topic)
// =========================================================================
const WEB_IMAGE_REJECTED_PATTERNS = [
  "commons-logo", "wikidata-logo", "wikipedia-logo", "wikipedia_logo",
  "wikimedia-logo", "wikimedia_logo", "nuvola", "crystal_clear",
  "ambox", "padlock", "question_book", "edit-clear", "disambig", "folder_hex",
  "symbol_", "icon_", "stub", "blue_pencil", "red_pencil", "gnome-", "gtk-",
  "flag_of_", "location_map", "locator_map", "map_of_"
];

function normalizeWebImageArabic(raw) {
  if (!raw) return "";
  return String(raw)
    .toLowerCase()
    .replace(/[\u064B-\u065F\u0670\u0640]/g, "")
    .replace(/[أإآٱ]/g, "ا")
    .replace(/ة/g, "ه")
    .replace(/ى/g, "ي")
    .replace(/ؤ/g, "و")
    .replace(/ئ/g, "ي")
    .replace(/[؟?!.,،؛:"'«»()\[\]{}]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

const WEB_IMAGE_REQUEST_PATTERNS = [
  "ارسم", "ارسملي", "ارسمي", "رسمه", "ولد صوره", "توليد صوره",
  "اعمل صوره", "اعملي صوره", "انشئ صوره", "صمم صوره", "صمملي صوره",
  "ابعت صوره", "ابعتلي صوره", "ابعت لي صوره",
  "رد بصوره", "رد عليا بصوره", "ترد عليا بصوره",
  "وريني صوره", "وريني صور", "وريني شكل", "ورينا صوره",
  "فرجني على صوره", "فرجني صوره", "اشوف صوره", "اشوف صور", "عايز اشوف", "نفسي اشوف",
  "هات صوره", "هاتلي صوره", "هات لي صوره", "هات من النت", "جيب من النت",
  "يجيب لي صوره", "تجيب لي صوره", "جيب لي صوره", "يجيبلي صوره", "تجيبلي صوره", "جيبلي صوره",
  "تقدر تجيب صوره", "تقدر تجيبلي صوره", "ممكن تجيب صوره", "ممكن تجيبلي صوره", "ممكن توريني",
  "ابحث عن صوره", "ابحث لي عن صوره", "دور على صوره", "دورلي على صوره",
  "عايز صوره", "عايز صور", "ممكن صوره", "اريد صوره", "محتاج صوره",
  "اديني صوره", "اعطني صوره", "ارسل لي صوره", "احضر لي صوره", "حطلي صوره",
  "اعرض صوره", "اعرض لي صوره", "اعرض صور",
  "صوره من النت", "صور من النت", "صوره على النت", "صوره من جوجل",
  "صوره حقيقيه", "صوره موثقه", "صوره للملك", "صوره للملكه", "صوره لشخص", "صوره شخص",
  "صوره اللاعب", "صوره الفنان", "صوره العالم", "صوره الرئيس", "صوره الدكتور", "صوره الشيخ",
  "صوره بتاع", "صوره بتاعه", "صوره بتاعت",
  "صوره ل", "صور ل", "صوره عن", "صور عن",
  "generate an image", "generate image", "create an image", "create image",
  "draw ", "draw me", "make an image", "make image", "reply with an image",
  "reply with image", "show me a photo", "show me the photo", "show me an image",
  "show me a picture", "show me picture", "show me photo", "show me image",
  "find an image", "find a photo", "find a picture", "search for an image", "search for a photo",
  "get me an image", "get me a photo", "get me a picture", "bring me a photo", "bring me an image",
  "photo from the internet", "image from the web", "picture from google",
  "verified photo", "verified image", "picture of ", "photo of ", "image of "
];

const WEB_IMAGE_ANALYSIS_PATTERNS = [
  "حلل هذه الصوره", "ما هذه الصوره", "اشرح الصوره",
  "ماذا في الصوره", "اقرا الصوره", "analyze this image", "describe this image",
  "what is in this image", "explain this image"
];

function isWebImageRequest(prompt, hasAttachedImage = false) {
  const trimmed = String(prompt || "").trim();
  if (!trimmed) return false;
  const normalized = normalizeWebImageArabic(trimmed);
  const lower = trimmed.toLowerCase();
  if (hasAttachedImage && WEB_IMAGE_ANALYSIS_PATTERNS.some((p) => normalized.includes(p) || lower.includes(p))) {
    return false;
  }
  if (WEB_IMAGE_REQUEST_PATTERNS.some((p) => normalized.includes(p) || lower.includes(p))) {
    return true;
  }
  const words = normalized.split(" ").filter(Boolean);
  if (!hasAttachedImage && words.length >= 2 && words.length <= 12 && (words[0] === "صوره" || words[0] === "صور")) {
    const second = words[1] || "";
    if (!["عامه", "جيده", "سيئه", "واضحه", "جميله", "افضل", "اكبر"].includes(second)) {
      return true;
    }
  }
  return false;
}

const WEB_IMAGE_CMD_PREFIX_RE = /^(?:(?:عايزك|ممكن|تقدر|لو\s+سمحت|من\s+فضلك|هل\s+يمكن(?:ك)?)\s+(?:ان(?:ك)?\s+)?(?:تجيب(?:ي)?\s*لي|يجيب\s*لي|جيب\s*لي|تجيبلي|يجيبلي|ترد\s+عليا\s+ب|توريني|تفرجني(?:\s+على)?|تعرض(?:ي)?\s*لي|تبعت(?:ي)?\s*لي|تحضر\s*لي|تبحث(?:\s+لي)?\s+عن|تدور(?:\s+لي)?\s+على)\s*(?:صورة|صوره|صور|شكل)(?:\s+(?:حقيقية|حقيقيه|موثقة|موثقه|جميلة|جميله|واضحة|واضحه|بتاعة|بتاعت|بتاع))?(?:\s+(?:عن|من|إلى|الى|لـ|على))?|(?:عايز\s+اشوف|نفسي\s+اشوف|فرجني\s+على|فرجني|دور\s+على|دورلي\s+على|ابحث\s+عن|ابحث\s+لي\s+عن|تجيب(?:ي)?\s*لي|يجيب\s*لي|جيب\s*لي|تجيبلي|يجيبلي|جيبلي|هات\s*لي|هاتلي|وريني|ورينا|اعرض(?:ي)?\s*لي|اعرض|ابعت\s*لي|ابعتلي|ابعت|اديني|اعطني|ارسل\s*لي|حطلي|حط\s+لي|عايز|محتاج|اريد)\s*(?:صورة|صوره|صور|شكل)(?:\s+(?:حقيقية|حقيقيه|موثقة|موثقه|جميلة|جميله|واضحة|واضحه|بتاعة|بتاعت|بتاع))?(?:\s+(?:عن|من|إلى|الى|لـ|على))?|(?:صورة|صوره|صور|شكل)(?:\s+(?:حقيقية|حقيقيه|موثقة|موثقه|جميلة|جميله|واضحة|واضحه|بتاعة|بتاعت|بتاع))?(?:\s+(?:عن|من|إلى|الى|لـ|على))?|show\s+me\s+(?:a\s+|the\s+)?(?:verified\s+)?(?:real\s+)?(?:photo|picture|image)\s+(?:of|for|about)?|search\s+(?:for\s+)?(?:an?\s+)?(?:image|photo|picture)\s+(?:of|for|about)?|find\s+(?:an?\s+)?(?:image|photo|picture)\s+(?:of|for|about)?|get\s+(?:me\s+)?(?:an?\s+)?(?:image|photo|picture)\s+(?:of|for|about)?|bring\s+(?:me\s+)?(?:an?\s+)?(?:image|photo|picture)\s+(?:of|for|about)?|photo\s+of|picture\s+of|image\s+of)\s*/i;
const WEB_IMAGE_FLUFF_RE = /(?:من\s+المرجع|من\s+الكتب|من\s+النت|على\s+النت|من\s+الانترنت|من\s+الإنترنت|على\s+الإنترنت|من\s+جوجل|على\s+جوجل|من\s+الويب|وقت\s+الغروب|بالله\s+عليك|لو\s+سمحت|من\s+فضلك|داخل\s+البرنامج|في\s+البرنامج|بتاعة|بتاعت|بتاع|حقيقية|حقيقيه|موثقة|موثقه|الشهير|المعروف|\bplease\b|\bverified\b|\breal\b|\bauthentic\b|from\s+book|from\s+the\s+internet|from\s+internet|from\s+the\s+web|from\s+google)/gi;

function cleanWebImageQuery(rawPrompt) {
  let cleaned = String(rawPrompt || "").replace(/[🖼️🎨🏛️]/g, " ").trim();
  for (let i = 0; i < 4; i++) {
    cleaned = cleaned.replace(WEB_IMAGE_CMD_PREFIX_RE, "").trim();
  }
  cleaned = cleaned.replace(WEB_IMAGE_FLUFF_RE, " ");
  cleaned = cleaned
    .replace(/^(?:لـ|عن|من|بـ|على)\s+/, "")
    .replace(/^(?:الشخص\s+اللي\s+اسمه|شخص\s+اسمه|اسمه)\s+/, "")
    .replace(/^لل(?=\S{2,})/, "ال")
    .replace(/[؟?!.,،؛:"'«»()\[\]{}]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  return cleaned;
}

function resolveWebEgyptologyImageAlias(cleaned) {
  const norm = normalizeWebImageArabic(cleaned);
  if (norm.includes("ابو سمبل") || norm.includes("abu simbel")) return "Abu Simbel temples";
  if (norm.includes("تمثال رمسيس") || norm.includes("المتحف المصري الكبير")) return "Colossus of Ramesses II Grand Egyptian Museum";
  if (norm.includes("الرامسيوم") || norm.includes("ramesseum")) return "Ramesseum";
  if (norm.includes("الكرنك") || norm.includes("karnak")) return "Karnak Temple Complex";
  if (norm.includes("معبد الاقصر") || norm.includes("luxor temple")) return "Luxor Temple";
  if (norm.includes("قادش") || norm.includes("kadesh")) return "Battle of Kadesh relief";
  if (norm.includes("نفرتاري") || norm.includes("nefertari")) return "Nefertari temple Abu Simbel";
  if (norm.includes("نفرتيتي") || norm.includes("nefertiti")) return "Nefertiti bust";
  if (norm.includes("حتشبسوت") || norm.includes("hatshepsut")) return "Hatshepsut";
  if (norm.includes("توت عنخ") || norm.includes("tutankhamun") || norm.includes("tutankhamen")) return "Mask of Tutankhamun";
  if (norm.includes("خوفو") || norm.includes("khufu")) return "Great Pyramid of Giza";
  if (norm.includes("خفرع") || norm.includes("khafre")) return "Pyramid of Khafre";
  if (norm.includes("منقرع") || norm.includes("menkaure")) return "Pyramid of Menkaure";
  if (norm.includes("اخناتون") || norm.includes("akhenaten")) return "Akhenaten";
  if (norm.includes("تحتمس") || norm.includes("thutmose")) return "Thutmose III";
  if (norm.includes("سيتي") || norm.includes("seti")) return "Seti I";
  if (norm.includes("حورس") || norm.includes("horus")) return "Horus";
  if (norm.includes("انوبيس") || norm.includes("anubis")) return "Anubis";
  if (norm.includes("ايزيس") || norm.includes("isis")) return "Isis";
  if (norm.includes("اوزوريس") || norm.includes("osiris")) return "Osiris";
  if (norm.includes("ابو الهول") || norm.includes("sphinx")) return "Great Sphinx of Giza";
  if (norm.includes("الاهرامات") || norm.includes("اهرام") || norm.includes("pyramids")) return "Giza pyramid complex";
  if (norm.includes("رمسيس") || norm.includes("rameses") || norm.includes("ramses")) return "Ramesses II";
  return null;
}

function expandWebImageQueries(cleanedQuery) {
  const variants = [];
  const addUnique = (v) => {
    const s = String(v || "").trim();
    if (s.length >= 2 && !variants.includes(s)) variants.push(s);
  };
  addUnique(cleanedQuery);
  const alias = resolveWebEgyptologyImageAlias(cleanedQuery);
  if (alias) addUnique(alias);
  if (cleanedQuery.startsWith("ل") && !cleanedQuery.startsWith("لل") && cleanedQuery.length >= 4) {
    addUnique(cleanedQuery.slice(1).trim());
  }
  const rolePrefixRe = /^(?:الملك|الملكة|الفرعون|الرئيس|الزعيم|الامير|الأمير|الاميرة|الأميرة|اللاعب|الكابتن|النجم|الفنان|الفنانة|الممثل|الممثلة|المطرب|المطربة|العالم|الدكتور|الدكتورة|دكتور|المهندس|الشيخ|الامام|الإمام|الشخص|king|queen|pharaoh|president|player|artist|doctor|dr\.?|sir)\s+/i;
  for (const v of [...variants]) {
    const stripped = v.replace(rolePrefixRe, "").trim();
    if (stripped && stripped !== v) addUnique(stripped);
  }
  return variants;
}

function isAcceptableWebMediaUrl(url, mime, queryText = "") {
  const lower = String(url || "").toLowerCase();
  if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false;
  const path = lower.split("?")[0];
  if (/\.(svg|pdf|djvu|ogg|ogv|webm|tif|tiff)$/i.test(path)) return false;
  const m = String(mime || "").toLowerCase().trim();
  if (m && !["image/jpeg", "image/jpg", "image/png", "image/webp"].includes(m)) return false;
  const fileName = path.split("/").pop() || "";
  const qLower = String(queryText || "").toLowerCase();
  const wantsMapOrFlag = qLower.includes("خريطة") || qLower.includes("map") || qLower.includes("علم ") || qLower.includes("flag");
  for (const bad of WEB_IMAGE_REJECTED_PATTERNS) {
    if (wantsMapOrFlag && (bad.includes("map") || bad.includes("flag"))) continue;
    if (fileName.includes(bad)) return false;
  }
  return true;
}

async function fetchJsonWithTimeout(url, timeoutMs = 5500) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(url, { signal: ctrl.signal, mode: "cors" });
    if (!res.ok) return null;
    return await res.json();
  } catch (_) {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

function scoreWebImageCandidate(title, extract, query, width, rankIdx = 5) {
  const normTitle = normalizeWebImageArabic(title);
  const normExtract = normalizeWebImageArabic(extract);
  const normQuery = normalizeWebImageArabic(query);
  const tokens = normQuery.split(" ").filter((t) => t.length >= 2);
  let score = Math.max(1, 10 - rankIdx) * 2;
  if (normQuery && normTitle.includes(normQuery)) score += 12;
  for (const tok of tokens) {
    if (normTitle.includes(tok)) score += 6;
    if (normExtract.includes(tok)) score += 2.5;
  }
  if (width >= 600) score += 2;
  return score;
}

async function queryWebWikipedia(query, wikiLang, byTitle = false) {
  const enc = encodeURIComponent(query);
  const apiUrl = byTitle
    ? `https://${wikiLang}.wikipedia.org/w/api.php?action=query&titles=${enc}&redirects=1&prop=pageimages|extracts|info&piprop=original|thumbnail&pithumbsize=1080&inprop=url&exintro=1&explaintext=1&format=json&origin=*`
    : `https://${wikiLang}.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${enc}&gsrlimit=5&prop=pageimages|extracts|info&piprop=original|thumbnail&pithumbsize=1080&inprop=url&exintro=1&explaintext=1&format=json&origin=*`;
  const data = await fetchJsonWithTimeout(apiUrl, 5500);
  const pages = data?.query?.pages;
  if (!pages) return [];

  const out = [];
  for (const pageObj of Object.values(pages)) {
    const title = String(pageObj?.title || "").trim();
    if (!title) continue;
    const thumb = pageObj?.thumbnail;
    const orig = pageObj?.original;
    const imageUrl = thumb?.source || orig?.source || "";
    const width = Number(thumb?.width || orig?.width || 0);
    const height = Number(thumb?.height || orig?.height || 0);
    if (!imageUrl || (width > 0 && width < 150) || (height > 0 && height < 130)) continue;
    const mime = /\.png/i.test(imageUrl) ? "image/png" : (/\.webp/i.test(imageUrl) ? "image/webp" : "image/jpeg");
    if (!isAcceptableWebMediaUrl(imageUrl, mime, query)) continue;
    const extract = String(pageObj?.extract || "").trim().slice(0, 420);
    const pageUrl = String(pageObj?.fullurl || "").trim() || `https://${wikiLang}.wikipedia.org/wiki/${encodeURIComponent(title.replace(/ /g, "_"))}`;
    out.push({
      title,
      imageUrl,
      pageUrl,
      width,
      height,
      description: extract,
      sourceName: wikiLang === "ar" ? "ويكيبيديا العربية" : "Wikipedia",
      score: scoreWebImageCandidate(title, extract, query, width, Number(pageObj?.index || 8)) + (byTitle ? 10 : 0)
    });
  }
  return out;
}

async function queryWebWikidataP18(query, lang) {
  const enc = encodeURIComponent(query);
  const searchUrl = `https://www.wikidata.org/w/api.php?action=wbsearchentities&search=${enc}&language=${lang}&uselang=${lang}&type=item&limit=3&format=json&origin=*`;
  const searchData = await fetchJsonWithTimeout(searchUrl, 5000);
  const first = searchData?.search?.[0];
  const qId = String(first?.id || "").trim();
  if (!qId) return null;

  const entityUrl = `https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${encodeURIComponent(qId)}&props=claims&format=json&origin=*`;
  const entityData = await fetchJsonWithTimeout(entityUrl, 5000);
  const fileName = entityData?.entities?.[qId]?.claims?.P18?.[0]?.mainsnak?.datavalue?.value;
  if (!fileName || typeof fileName !== "string") return null;

  const imageUrl = `https://commons.wikimedia.org/wiki/Special:FilePath/${encodeURIComponent(fileName.replace(/ /g, "_"))}?width=1080`;
  const mime = /\.png$/i.test(fileName) ? "image/png" : (/\.webp$/i.test(fileName) ? "image/webp" : "image/jpeg");
  if (!isAcceptableWebMediaUrl(imageUrl, mime, query)) return null;
  return {
    title: String(first?.label || query).trim(),
    imageUrl,
    pageUrl: `https://www.wikidata.org/wiki/${qId}`,
    width: 1080,
    height: 1080,
    description: String(first?.description || "").trim(),
    sourceName: lang === "ar" ? "ويكي بيانات (Wikidata)" : "Wikidata",
    score: 20
  };
}

async function queryWebWikimediaCommons(query) {
  const enc = encodeURIComponent(query);
  const apiUrl = `https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=${enc}&gsrlimit=6&prop=imageinfo|info&iiprop=url|mime|size|extmetadata&iiurlwidth=1080&inprop=url&format=json&origin=*`;
  const data = await fetchJsonWithTimeout(apiUrl, 5500);
  const pages = data?.query?.pages;
  if (!pages) return [];

  const out = [];
  for (const pageObj of Object.values(pages)) {
    const fileTitle = String(pageObj?.title || "").replace(/^File:/i, "").trim();
    const info = pageObj?.imageinfo?.[0];
    if (!info) continue;
    const imageUrl = info.thumburl || info.url || "";
    const width = Number(info.thumbwidth || info.width || 0);
    const height = Number(info.thumbheight || info.height || 0);
    const mime = String(info.mime || "").toLowerCase();
    if (!imageUrl || (width > 0 && width < 150) || (height > 0 && height < 130)) continue;
    if (!isAcceptableWebMediaUrl(imageUrl, mime, query)) continue;
    const rawDesc = String(info?.extmetadata?.ImageDescription?.value || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim().slice(0, 320);
    out.push({
      title: fileTitle.replace(/\.[^.]+$/, "").replace(/_/g, " "),
      imageUrl,
      pageUrl: String(pageObj?.fullurl || "").trim() || `https://commons.wikimedia.org/wiki/File:${encodeURIComponent(fileTitle.replace(/ /g, "_"))}`,
      width,
      height,
      description: rawDesc,
      sourceName: "Wikimedia Commons",
      score: scoreWebImageCandidate(fileTitle, rawDesc, query, width, 4)
    });
  }
  return out;
}

async function resolveSearchSubjectViaGemini(rawPrompt) {
  const apiKey = extractGeminiApiKey(state.geminiApiKey);
  if (!apiKey) return null;
  try {
    const res = await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey
      },
      body: JSON.stringify({
        contents: [{
          role: "user",
          parts: [{
            text: `Extract ONLY the exact Wikipedia article title (English or Arabic, 1-5 words, no quotes or extra words) for the person, monument, or thing requested here: "${rawPrompt}"`
          }]
        }],
        generationConfig: { temperature: 0.1, maxOutputTokens: 24 }
      })
    });
    if (!res.ok) return null;
    const json = await res.json();
    const txt = String(json?.candidates?.[0]?.content?.parts?.[0]?.text || "").replace(/["'\n]/g, "").trim();
    return txt.length >= 2 && txt.length <= 64 ? txt : null;
  } catch (_) {
    return null;
  }
}

function preloadWebImage(url, timeoutMs = 4500) {
  return new Promise((resolve) => {
    if (typeof Image === "undefined") {
      resolve(true);
      return;
    }
    let settled = false;
    const img = new Image();
    img.referrerPolicy = "no-referrer";
    const timer = setTimeout(() => {
      if (!settled) {
        settled = true;
        resolve(false);
      }
    }, timeoutMs);
    img.onload = () => {
      if (!settled) {
        settled = true;
        clearTimeout(timer);
        resolve((img.naturalWidth || 200) >= 80);
      }
    };
    img.onerror = () => {
      if (!settled) {
        settled = true;
        clearTimeout(timer);
        resolve(false);
      }
    };
    img.src = url;
  });
}

async function fetchInternetImage(rawPrompt, bookHits = [], isAr = true) {
  const cleaned = cleanWebImageQuery(rawPrompt);
  const queries = expandWebImageQueries(cleaned);
  if (queries.length === 0) {
    return { isSuccess: false, cleanedQuery: cleaned || rawPrompt };
  }

  const collectForQueries = async (qList) => {
    const candidates = [];
    for (const q of qList.slice(0, 4)) {
      const [arTitle, arSearch, enTitle, enSearch, wdAr, wdEn] = await Promise.all([
        queryWebWikipedia(q, "ar", true),
        queryWebWikipedia(q, "ar", false),
        queryWebWikipedia(q, "en", true),
        queryWebWikipedia(q, "en", false),
        queryWebWikidataP18(q, "ar"),
        queryWebWikidataP18(q, "en")
      ]);
      candidates.push(...arTitle, ...arSearch, ...enTitle, ...enSearch);
      if (wdAr) candidates.push(wdAr);
      if (wdEn) candidates.push(wdEn);
      if (candidates.length < 3) {
        candidates.push(...(await queryWebWikimediaCommons(q)));
      }
      if (candidates.length >= 4) break;
    }
    return candidates;
  };

  let candidates = await collectForQueries(queries);
  if (candidates.length === 0) {
    const geminiSubject = await resolveSearchSubjectViaGemini(rawPrompt);
    if (geminiSubject) {
      candidates = await collectForQueries([geminiSubject]);
    }
  }

  const seenUrls = new Set();
  const ranked = candidates
    .filter((c) => {
      if (!c?.imageUrl || seenUrls.has(c.imageUrl)) return false;
      seenUrls.add(c.imageUrl);
      return true;
    })
    .sort((a, b) => b.score - a.score);

  for (const cand of ranked.slice(0, 5)) {
    const ok = await preloadWebImage(cand.imageUrl, 4500);
    if (!ok) continue;
    const ragNote = bookHits?.[0]
      ? (isAr
          ? `\n\n📖 **ارتباط بالمرجع:** ${bookHits[0].bookTitle} (${bookHits[0].pageRange})\n${String(bookHits[0].content || "").slice(0, 220).trim()}`
          : `\n\n📖 **Reference Match:** ${bookHits[0].bookTitle} (${bookHits[0].pageRange})`)
      : "";
    const captionText = isAr
      ? `🖼️ **صورة من الإنترنت: ${cand.title}**\n📌 **المصدر:** ${cand.sourceName}${cand.description ? `\n\n${cand.description}` : ""}${ragNote}`
      : `🖼️ **Image from the Web: ${cand.title}**\n📌 **Source:** ${cand.sourceName}${cand.description ? `\n\n${cand.description}` : ""}${ragNote}`;
    const webSrc = { title: `🖼️ ${cand.sourceName}: ${cand.title}`, uri: cand.pageUrl };
    const bookSrcs = (bookHits || []).slice(0, 2).map((h) => ({
      title: `${h.bookTitle} • ${h.pageRange}`,
      uri: `#book-${encodeURIComponent(h.bookId)}`
    }));
    return {
      isSuccess: true,
      imageUrl: cand.imageUrl,
      pageUrl: cand.pageUrl,
      title: cand.title,
      sourceName: cand.sourceName,
      captionText,
      sources: [webSrc, ...bookSrcs]
    };
  }

  return {
    isSuccess: false,
    cleanedQuery: cleaned || rawPrompt,
    captionText: isAr
      ? `لم أتمكن من العثور على صورة موثقة لـ «${cleaned || rawPrompt}» الآن. جرّب كتابة الاسم بوضوح (مثال: «وريني صورة توت عنخ آمون» أو «وريني صورة محمد صلاح») وتأكد من الاتصال بالإنترنت.`
      : `I could not find a verified web image for "${cleaned || rawPrompt}" right now. Try writing the full name clearly and ensure you are online.`,
    sources: (bookHits || []).slice(0, 2).map((h) => ({
      title: `${h.bookTitle} • ${h.pageRange}`,
      uri: `#book-${encodeURIComponent(h.bookId)}`
    }))
  };
}

function openWebImageLightbox(imageUrl, title = "", pageUrl = "", sourceName = "") {
  if (!imageUrl || typeof document === "undefined") return;
  document.getElementById("webFetchedImageLightbox")?.remove();
  const isAr = state.lang === "ar";
  const overlay = document.createElement("div");
  overlay.id = "webFetchedImageLightbox";
  overlay.className = "web-image-lightbox";
  overlay.setAttribute("role", "dialog");
  overlay.setAttribute("aria-modal", "true");
  overlay.innerHTML = `
    <div class="web-image-lightbox-card liquid-glass">
      <div class="web-image-lightbox-head">
        <span class="web-image-lightbox-title">${escapeHtml(title || (isAr ? "معاينة الصورة" : "Image Preview"))}</span>
        <button type="button" class="circle-btn web-lightbox-close" aria-label="Close">✕</button>
      </div>
      <div class="web-image-lightbox-body">
        <img src="${escapeHtml(imageUrl)}" alt="${escapeHtml(title || "Preview")}" referrerpolicy="no-referrer" />
      </div>
      <div class="web-image-lightbox-foot">
        <span class="web-lightbox-source-badge">${escapeHtml(sourceName || "Web")}</span>
        <div class="web-lightbox-actions">
          ${pageUrl && /^https?:\/\//i.test(pageUrl) ? `<a class="msg-act-btn" href="${escapeHtml(pageUrl)}" target="_blank" rel="noopener noreferrer">🌐 ${isAr ? "المصدر" : "Source"}</a>` : ""}
          <a class="msg-act-btn" href="${escapeHtml(imageUrl)}" target="_blank" rel="noopener noreferrer">↗️ ${isAr ? "فتح الصورة" : "Open Full"}</a>
        </div>
      </div>
    </div>
  `;
  const closeFn = () => {
    document.removeEventListener("keydown", escHandler);
    overlay.remove();
  };
  const escHandler = (ev) => {
    if (ev.key === "Escape") closeFn();
  };
  document.addEventListener("keydown", escHandler);
  overlay.addEventListener("click", (ev) => {
    if (ev.target === overlay || ev.target.closest(".web-lightbox-close")) closeFn();
  });
  document.body.appendChild(overlay);
}

// =========================================================================
// Gemini API Live Streaming (Key OR Proxy) & Instant Book Synthesis
// =========================================================================
async function sendMessage(rawPrompt) {
  const prompt = rawPrompt.trim();
  if ((!prompt && !state.attachedImageDataUrl) || state.isGenerating) return;

  const isAr = state.lang === "ar";
  const userText = prompt || (isAr ? "حلّل هذه الصورة بدقة وتفصيل" : "Analyze this image in detail");
  const isDeepResearch = state.deepResearchMode;
  const attachedImg = state.attachedImageDataUrl;
  const attachedMime = state.attachedImageMime || "image/jpeg";
  const wantsWebImage = isWebImageRequest(userText, Boolean(attachedImg));

  state.deepResearchMode = false;
  state.attachedImageDataUrl = null;
  state.attachedImageMime = null;
  state.isGenerating = true;
  autoFollowWebScroll = true;
  const inputEl = document.getElementById("chatInput");
  if (inputEl) {
    inputEl.value = "";
    inputEl.style.height = "28px";
  }
  const desktopInputEl = document.getElementById("desktopMessageInput");
  if (desktopInputEl) {
    desktopInputEl.value = "";
  }
  renderComposerPills();

  const sid = state.currentSessionId;
  const existingMsgs = [...(state.messagesBySession[sid] || [])];
  const now = Date.now();
  const userMsg = {
    id: uid("msg"),
    sender: "USER",
    text: userText,
    timestamp: now,
    imageDataUrl: attachedImg
  };
  appendMessageToSession(sid, userMsg, userText.slice(0, 42));

  const aiMsgId = uid("msg");
  const aiMsg = {
    id: aiMsgId,
    sender: "AI",
    persona: state.gem,
    text: wantsWebImage
      ? (isAr ? "🔍 جارٍ البحث عن الصورة المطلوبة من الإنترنت..." : "🔍 Searching the internet for your requested image...")
      : (isDeepResearch
          ? (isAr ? "🔬 مسح المكتبة الأثرية وتجميع المصادر..." : "🔬 Scanning Egyptology library & sources...")
          : (isAr ? "⚡ جارٍ التحضير..." : "⚡ Preparing reply...")),
    timestamp: now + 1,
    groundingSources: []
  };
  appendMessageToSession(sid, aiMsg);
  setAvatarStatus(isAr ? "جارٍ التوليد..." : "Thinking...");
  playRamsesAnimation(["Think_HandOnChin", "Think", "Think_LookUp"], { loop: true, targetIds: ["ramsesModelViewer"] });

  try {
    const cfg = state.devConfig;
    const maxChunks = isDeepResearch ? Number(cfg.deepResearchMaxChunks || 24) : 4;
    const bookHits = retrieveBookPassages(userText, maxChunks, isDeepResearch ? 5 : 2);

    if (wantsWebImage) {
      const imgResult = await fetchInternetImage(userText, bookHits, isAr);
      aiMsg.needsGuestOAuth = false;
      const finalText = imgResult.captionText || "";
      if (imgResult.isSuccess && imgResult.imageUrl) {
        updateMessageFetchedImage(sid, aiMsgId, imgResult);
      }
      updateMessageText(sid, aiMsgId, finalText, true);
      updateMessageSources(sid, aiMsgId, imgResult.sources || []);
      persistSessionSnapshotToFirebase(sid);

      if (state.autoSpeak && finalText) {
        speakText(finalText.slice(0, 700), { messageId: aiMsgId });
      } else {
        playRamsesAnimation(["Explain_OpenHands", "Idle_Normal", "Idle"], { loop: true, targetIds: ["ramsesModelViewer"] });
      }
      return;
    }

    if (isDeepResearch) {
      const distinctBooks = new Set(bookHits.map((b) => b.bookId)).size;
      updateMessageText(
        sid,
        aiMsgId,
        isAr
          ? `📚 تم جمع ${bookHits.length} فقرة من ${distinctBooks} كتاباً (أولوية ${cfg.deepResearchBookWeightPercent}%) — جارٍ صياغة التقرير...`
          : `📚 Collected ${bookHits.length} passages from ${distinctBooks} volumes (${cfg.deepResearchBookWeightPercent}% priority) — synthesizing...`,
        false
      );
    }

    const sources = bookHits.map((h) => ({
      title: `${h.bookTitle} • ${h.pageRange}`,
      uri: `#book-${encodeURIComponent(h.bookId)}`
    }));

    let finalText = "";
    if (hasValidPersonalApiKey()) {
      state.pendingGuestPrompt = null;
      finalText = await streamGeminiResponse({
        prompt: userText,
        history: existingMsgs,
        bookHits,
        isDeepResearch,
        attachedImg,
        attachedMime,
        onChunk: (partial) => updateMessageText(sid, aiMsgId, partial, false)
      });
      updateMessageText(sid, aiMsgId, finalText, true);
    } else {
      state.pendingGuestPrompt = {
        prompt: userText,
        isDeepResearch,
        attachedImg,
        attachedMime
      };
      aiMsg.needsGuestOAuth = true;
      finalText = buildOfflineBookSynthesis(userText, bookHits, isDeepResearch, isAr);
      updateMessageText(sid, aiMsgId, finalText, true);
      renderMessages();
    }

    updateMessageSources(sid, aiMsgId, sources);
    persistSessionSnapshotToFirebase(sid);

    if (state.autoSpeak && finalText) {
      speakText(finalText.slice(0, 1400), { messageId: aiMsgId });
    } else {
      playRamsesAnimation(["Explain_OpenHands", "Idle_Normal", "Idle"], { loop: true, targetIds: ["ramsesModelViewer"] });
    }
    if (state.notifEnabled && document.hidden) {
      dispatchWebNotification(
        isAr ? "👑 رد اسأل رمسيس جاهز" : "👑 Ask Ramses replied",
        finalText.replace(/\s+/g, " ").slice(0, 140)
      );
    }
  } catch (err) {
    const errText = isAr
      ? `حدث خطأ أثناء الاتصال: ${redactApiKey(err.message)}`
      : `Connection error: ${redactApiKey(err.message)}`;
    updateMessageText(sid, aiMsgId, errText, true, true);
    playRamsesAnimation(["Idle_Normal", "Idle"], { loop: true, targetIds: ["ramsesModelViewer"] });
  } finally {
    state.isGenerating = false;
    if (!window.speechSynthesis?.speaking) {
      playRamsesAnimation(["Idle_Normal", "Idle"], { loop: true, targetIds: ["ramsesModelViewer"] });
    }
  }
}

function extractGeminiApiKey(raw) {
  const s = String(raw || "").trim();
  if (!s) return "";
  const aizaMatch = s.match(/AIza[0-9A-Za-z_-]{20,}/);
  if (aizaMatch) return aizaMatch[0];
  const cleaned = s.replace(/\s+/g, "");
  return cleaned.length >= 20 && !cleaned.includes("://") ? cleaned : "";
}

function hasValidPersonalApiKey() {
  return Boolean(extractGeminiApiKey(state.geminiApiKey));
}

function redactApiKey(text) {
  const tok = state.geminiApiKey;
  let out = String(text || "");
  if (tok) out = out.split(tok).join("[REDACTED_KEY]");
  return out.replace(/AIza[0-9A-Za-z_-]{16,}/g, "[REDACTED_KEY]");
}

const deadGeminiModels = new Set();
let verifiedFastGeminiModel = "";
const discoveredModelsByKeySuffix = new Map();

function sanitizeErrorSnippet(raw) {
  const txt = String(raw || "").trim();
  if (txt.startsWith("{")) {
    try {
      const parsed = JSON.parse(txt);
      if (parsed?.error?.message) {
        return redactApiKey(String(parsed.error.message))
          .replace(/\s+/g, " ")
          .trim()
          .slice(0, 180);
      }
    } catch {}
  }
  return redactApiKey(txt)
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 160);
}

function mapUiModelToApiCandidates(modelId, isLiveVoice = false) {
  if (isLiveVoice) {
    return [
      "gemini-3.1-flash-lite-preview",
      "gemini-3-flash-preview",
      "gemini-2.5-flash-lite",
      "gemini-2.5-flash",
      "gemini-flash-lite-latest",
      "gemini-flash-latest"
    ];
  }
  switch (modelId) {
    case "gemini-4-hydrogen":
    case "gemini-3.8-flash":
      return [
        "gemini-3-flash-preview",
        "gemini-3.1-flash-lite-preview",
        "gemini-flash-latest",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.5-pro",
        "gemini-pro-latest"
      ];
    case "gemini-3.1-flash-lite":
      return [
        "gemini-3.1-flash-lite-preview",
        "gemini-3-flash-preview",
        "gemini-flash-lite-latest",
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash",
        "gemini-flash-latest"
      ];
    case "gemini-2.5-pro":
      return [
        "gemini-2.5-pro",
        "gemini-pro-latest",
        "gemini-3-flash-preview",
        "gemini-2.5-flash",
        "gemini-flash-latest"
      ];
    case "gemini-2.5-flash":
    case "gemini-2.0-flash":
    default:
      return [
        "gemini-3-flash-preview",
        "gemini-3.1-flash-lite-preview",
        "gemini-flash-latest",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-flash-lite-latest",
        "gemini-2.5-pro"
      ];
  }
}

function resolveDirectGeminiModels(modelId, isLiveVoice = false, apiKey = "") {
  const candidates = [];
  if (verifiedFastGeminiModel && !deadGeminiModels.has(verifiedFastGeminiModel)) {
    candidates.push(verifiedFastGeminiModel);
  }
  const keyTag = apiKey ? apiKey.slice(-8) : "";
  const discovered = keyTag ? discoveredModelsByKeySuffix.get(keyTag) : null;
  if (Array.isArray(discovered) && discovered.length > 0) {
    candidates.push(...discovered);
  }
  candidates.push(...mapUiModelToApiCandidates(modelId, isLiveVoice));
  const unique = candidates.filter((v, i, a) => v && a.indexOf(v) === i);
  const alive = unique.filter((v) => !deadGeminiModels.has(v));
  if (alive.length > 0) return alive;
  deadGeminiModels.clear();
  return unique;
}

async function discoverActiveGeminiModels(apiKey, signal = null) {
  if (!apiKey) return [];
  const keyTag = apiKey.slice(-8);
  const cached = discoveredModelsByKeySuffix.get(keyTag);
  if (Array.isArray(cached) && cached.length > 0) return cached;

  try {
    const ctrl = new AbortController();
    const onAbort = () => ctrl.abort();
    if (signal) {
      if (signal.aborted) return [];
      signal.addEventListener("abort", onAbort, { once: true });
    }
    const t = setTimeout(() => ctrl.abort(), 9000);
    let res;
    try {
      res = await fetch("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100", {
        method: "GET",
        cache: "no-store",
        headers: { "x-goog-api-key": apiKey },
        signal: ctrl.signal
      });
    } finally {
      clearTimeout(t);
      if (signal) signal.removeEventListener("abort", onAbort);
    }
    if (!res?.ok) return [];
    const data = await res.json().catch(() => null);
    const list = Array.isArray(data?.models) ? data.models : [];
    const scoreModel = (id) => {
      if (id === "gemini-3-flash-preview") return 100;
      if (id === "gemini-3.1-flash-lite-preview") return 98;
      if (id === "gemini-flash-latest") return 95;
      if (id.startsWith("gemini-4")) return 92;
      if (id.startsWith("gemini-3") && id.includes("flash")) return 90;
      if (id === "gemini-2.5-flash") return 85;
      if (id === "gemini-2.5-flash-lite") return 82;
      if (id === "gemini-flash-lite-latest") return 80;
      if (id === "gemini-2.5-pro") return 75;
      if (id.startsWith("gemini-3")) return 70;
      if (id.includes("flash")) return 65;
      if (id.includes("pro")) return 55;
      return 30;
    };
    const filtered = list
      .filter((m) => {
        const methods = Array.isArray(m?.supportedGenerationMethods) ? m.supportedGenerationMethods : [];
        if (!methods.includes("generateContent")) return false;
        const short = String(m?.name || "").replace(/^models\//, "");
        if (!short || !short.startsWith("gemini")) return false;
        if (/(embedding|imagen|veo|tts|audio|live|aqa|robotics|image|computer-use|deep-research|1\.0|1\.5|2\.0)/i.test(short)) return false;
        return !deadGeminiModels.has(short);
      })
      .map((m) => String(m.name).replace(/^models\//, ""))
      .sort((a, b) => scoreModel(b) - scoreModel(a));
    if (filtered.length > 0) {
      discoveredModelsByKeySuffix.set(keyTag, filtered);
    }
    return filtered;
  } catch {
    return [];
  }
}

async function consumeSseReader(res, onChunk, isAr, chunkTimeoutMs = 24000, parentSignal = null) {
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let accumulated = "";
  let buffer = "";
  let inlineErrorMsg = "";
  let finishReason = "";

  const processLine = (rawLine) => {
    const trimmed = String(rawLine || "").trim();
    if (!trimmed || !trimmed.startsWith("data:")) return;
    const payload = trimmed.slice(5).trim();
    if (!payload || payload === "[DONE]") return;
    try {
      const parsed = JSON.parse(payload);
      if (parsed?.error?.message) {
        inlineErrorMsg = sanitizeErrorSnippet(parsed.error.message);
        return;
      }
      if (parsed?.promptFeedback?.blockReason) {
        finishReason = String(parsed.promptFeedback.blockReason);
      }
      const cand = parsed?.candidates?.[0];
      if (cand?.finishReason) finishReason = String(cand.finishReason);
      const parts = cand?.content?.parts || [];
      for (const p of parts) {
        if (p?.thought) continue;
        if (p?.text) {
          accumulated += p.text;
          onChunk(accumulated);
        }
      }
    } catch {}
  };

  const readWithTimeout = () => {
    if (!chunkTimeoutMs) return reader.read();
    return new Promise((resolve, reject) => {
      let settled = false;
      const onParentAbort = () => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        reader.cancel().catch(() => {});
        reject(new DOMException("Aborted", "AbortError"));
      };
      if (parentSignal) {
        if (parentSignal.aborted) {
          onParentAbort();
          return;
        }
        parentSignal.addEventListener("abort", onParentAbort, { once: true });
      }
      const timer = setTimeout(() => {
        if (settled) return;
        settled = true;
        if (parentSignal) parentSignal.removeEventListener("abort", onParentAbort);
        reader.cancel().catch(() => {});
        reject(new Error("STREAM_CHUNK_TIMEOUT"));
      }, chunkTimeoutMs);
      reader.read().then(
        (resVal) => {
          if (settled) return;
          settled = true;
          clearTimeout(timer);
          if (parentSignal) parentSignal.removeEventListener("abort", onParentAbort);
          resolve(resVal);
        },
        (err) => {
          if (settled) return;
          settled = true;
          clearTimeout(timer);
          if (parentSignal) parentSignal.removeEventListener("abort", onParentAbort);
          reject(err);
        }
      );
    });
  };

  while (true) {
    const { value, done } = await readWithTimeout();
    if (done) {
      buffer += decoder.decode();
      if (buffer.trim()) {
        for (const tailLine of buffer.split(/\r?\n/)) {
          processLine(tailLine);
        }
      }
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() || "";

    for (const line of lines) {
      processLine(line);
    }
  }
  if (!accumulated.trim()) {
    if (inlineErrorMsg) {
      throw new Error(`GEMINI_INLINE_ERROR:${inlineErrorMsg}`);
    }
    if (finishReason === "SAFETY" || finishReason === "RECITATION" || finishReason === "PROHIBITED_CONTENT") {
      throw new Error(
        isAr
          ? `تم حجب الرد مؤقتاً بواسطة سياسة الأمان (${finishReason}). أعد صياغة السؤال.`
          : `Response blocked by safety policy (${finishReason}). Please rephrase.`
      );
    }
    throw new Error("EMPTY_SSE_STREAM");
  }
  return accumulated;
}

function extractTextFromGenerateJson(data) {
  const parts = data?.candidates?.[0]?.content?.parts || [];
  let text = "";
  for (const p of parts) {
    if (p?.thought) continue;
    if (p?.text) text += p.text;
  }
  return text.trim();
}

async function streamGeminiResponse({
  prompt,
  history,
  bookHits,
  isDeepResearch,
  attachedImg,
  attachedMime,
  attachedAudio = null,
  attachedAudioMime = "audio/webm",
  onChunk,
  isLiveVoice = false,
  signal = null
}) {
  const isAr = state.lang === "ar";
  const personalApiKey = extractGeminiApiKey(state.geminiApiKey);
  if (!personalApiKey) {
    renderAuthStatus();
    throw new Error(
      isAr
        ? "يرجى إضافة مفتاح Google AI Studio الشخصي (1.5M توكن يومياً) للرد السحابي المباشر."
        : "Please add your personal Google AI Studio API key (1.5M daily tokens)."
    );
  }

  const weight = Number(state.devConfig.deepResearchBookWeightPercent || 85);
  const customDir = (state.devConfig.customDirective || "").trim();

  const bookBlock = bookHits.length
    ? `\n\n[ARCHAEOLOGICAL BOOK ARCHIVE CONTEXT — PRIORITY ${weight}%]:\n` +
      bookHits.map((b, i) => `(${i + 1}) [${b.bookTitle} | ${b.pageRange}] ${b.title}: ${b.content}`).join("\n")
    : "";

  const sysInstruction = [
    state.gem === "GEMINI_DEFAULT"
      ? "You are Gemini, a fast, helpful modern AI assistant."
      : "You are King Ramses II (Ask Ramses), Pharaoh of Egypt's 19th Dynasty & modern AI guide. For historical/Egyptology questions speak with regal clarity and cite provided books/pages; for modern tech/coding/general topics answer directly and accurately without forced roleplay.",
    isLiveVoice
      ? (isAr
          ? "وضع المكالمة الصوتية الحية: أجب فوراً بأسلوب كلامي طبيعي ومباشر في ٢ إلى ٤ جمل واضحة بدون جداول أو تنسيق ماركداون أو رموز (# أو *)."
          : "LIVE VOICE CALL MODE: Reply immediately in 2-4 crisp conversational sentences suited to speech aloud, without Markdown symbols or tables.")
      : (isAr ? "أجب باللغة العربية الواضحة والمنظمة وبسرعة وإيجاز مفيد." : "Respond in clear, structured, crisp English."),
    isDeepResearch
      ? `DEEP RESEARCH MODE ACTIVE: Rely primarily (${weight}%+) on the Book Archive passages provided below. Produce a structured multi-section academic report with a Markdown comparison table and explicit book + page citations.`
      : "",
    customDir ? `USER CUSTOM DIRECTIVE: ${customDir}` : ""
  ].filter(Boolean).join("\n") + bookBlock;

  const contents = [];
  const historySliceCount = isLiveVoice ? -4 : -6;
  const isErrorLikeHistory = (m) => {
    if (!m || m.isError) return true;
    const t = String(m.text || "").trim();
    if (!t) return true;
    return /^(حدث خطأ أثناء الاتصال:|Connection error:|تعذر الرد:|Reply failed:|⚡ جارٍ التحضير|🔬 مسح المكتبة)/i.test(t);
  };
  for (const m of (history || []).slice(historySliceCount)) {
    if (isErrorLikeHistory(m)) continue;
    const role = m.sender === "USER" ? "user" : "model";
    const textPart = isLiveVoice ? String(m.text).slice(0, 600) : String(m.text);
    const prev = contents[contents.length - 1];
    if (prev && prev.role === role) {
      prev.parts.push({ text: textPart });
    } else {
      contents.push({ role, parts: [{ text: textPart }] });
    }
  }
  while (contents.length > 0 && contents[0].role !== "user") {
    contents.shift();
  }
  while (contents.length > 0 && contents[contents.length - 1].role === "user") {
    contents.pop();
  }

  const userParts = [{ text: prompt || (isAr ? "مرحباً" : "Hello") }];
  if (attachedImg && attachedImg.includes(",")) {
    userParts.push({
      inlineData: {
        mimeType: attachedMime,
        data: attachedImg.split(",")[1]
      }
    });
  }
  if (attachedAudio) {
    const cleanAudioB64 = attachedAudio.includes(",") ? attachedAudio.split(",")[1] : attachedAudio;
    userParts.push({
      inlineData: {
        mimeType: attachedAudioMime || "audio/webm",
        data: cleanAudioB64
      }
    });
  }
  contents.push({ role: "user", parts: userParts });

  const baseGenConfig = {
    temperature: isDeepResearch ? 0.58 : (isLiveVoice ? 0.65 : 0.7),
    maxOutputTokens: isDeepResearch ? 6144 : (isLiveVoice ? 420 : 2560)
  };

  const modelsToTry = [...resolveDirectGeminiModels(state.model, isLiveVoice, personalApiKey)];
  const triedModels = new Set();
  let discoveredOnce = false;
  let lastErrorMsg = "";
  let sawRateLimit = false;
  let sawTimeout = false;
  let sawNetworkUnreachable = false;
  let sawServerIssue = false;
  const firstByteTimeoutMs = isLiveVoice ? 9000 : (isDeepResearch ? 26000 : 14000);
  const chunkTimeoutMs = isLiveVoice ? 12000 : 24000;

  const delayMs = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  const postGeminiWithTimeout = async (url, payloadObj) => {
    const reqCtrl = new AbortController();
    let timedOut = false;
    const onParentAbort = () => reqCtrl.abort();
    if (signal) {
      if (signal.aborted) reqCtrl.abort();
      else signal.addEventListener("abort", onParentAbort, { once: true });
    }
    const timeoutHandle = setTimeout(() => {
      timedOut = true;
      reqCtrl.abort();
    }, firstByteTimeoutMs);
    try {
      return await fetch(url, {
        method: "POST",
        cache: "no-store",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": personalApiKey
        },
        body: JSON.stringify(payloadObj),
        signal: reqCtrl.signal
      });
    } catch (fetchErr) {
      if (timedOut && !signal?.aborted) {
        throw new Error("REQUEST_TIMEOUT");
      }
      throw fetchErr;
    } finally {
      clearTimeout(timeoutHandle);
      if (signal) signal.removeEventListener("abort", onParentAbort);
    }
  };

  const inspectHttpFailure = async (res, targetModel) => {
    const rawErr = sanitizeErrorSnippet(await res.text().catch(() => ""));
    const isInvalidKey =
      res.status === 401 ||
      (res.status === 400 && (/API_KEY_INVALID|API key not valid/i).test(rawErr));
    if (isInvalidKey) {
      throw Object.assign(
        new Error(
          isAr
            ? "مفتاح Google AI Studio غير صالح أو منتهي الصلاحية. افتح 👤 وأضف مفتاحاً صحيحاً من aistudio.google.com/apikey."
            : "Your Google AI Studio API key is invalid or expired. Tap 👤 and paste a valid key from aistudio.google.com/apikey."
        ),
        { fatalAuth: true }
      );
    }
    if (res.status === 403) {
      throw Object.assign(
        new Error(
          isAr
            ? "تم رفض الصلاحية لمفتاح API الخاص بك (403). تأكد من تفعيل Generative Language API على حسابك."
            : "API key permission denied (403). Verify Generative Language API is enabled on your key."
        ),
        { fatalAuth: true }
      );
    }
    if (res.status === 400) {
      lastErrorMsg = rawErr || "HTTP 400 Bad Request";
      return "retry_model";
    }
    if (res.status === 404) {
      deadGeminiModels.add(targetModel);
      if (verifiedFastGeminiModel === targetModel) verifiedFastGeminiModel = "";
      lastErrorMsg = rawErr || `Model ${targetModel} not available (404)`;
      if (!discoveredOnce) {
        discoveredOnce = true;
        const freshModels = await discoverActiveGeminiModels(personalApiKey, signal);
        for (const fm of freshModels) {
          if (!triedModels.has(fm) && !modelsToTry.includes(fm)) {
            modelsToTry.push(fm);
          }
        }
      }
      return "retry_model";
    }
    if (res.status === 429) {
      sawRateLimit = true;
      lastErrorMsg = isAr
        ? "تم تجاوز الحد المؤقت لطلبات مفتاحك الشخصي (429). انتظر ثوانٍ وأعد المحاولة."
        : "Personal API key rate limit reached (429). Please retry in a few seconds.";
      return "retry_model";
    }
    if (res.status >= 500) {
      sawServerIssue = true;
      lastErrorMsg = isAr
        ? "خادم Gemini مزدحم مؤقتاً (5xx)، حاول مرة أخرى بعد لحظة."
        : "Gemini service temporarily busy (5xx). Please retry in a moment.";
      return "fallback_non_stream";
    }
    lastErrorMsg = rawErr || `Error ${res.status}`;
    throw new Error(lastErrorMsg);
  };

  const tryNonStreamingGenerate = async (targetModel, bodyObj) => {
    const nonStreamEndpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(targetModel)}:generateContent`;
    if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
    let res = await postGeminiWithTimeout(nonStreamEndpoint, bodyObj);
    if (res.status === 400 && bodyObj.generationConfig.thinkingConfig) {
      delete bodyObj.generationConfig.thinkingConfig;
      res = await postGeminiWithTimeout(nonStreamEndpoint, bodyObj);
    }
    if (res.ok) {
      const json = await res.json();
      const text = extractTextFromGenerateJson(json);
      if (text) {
        onChunk(text);
        verifiedFastGeminiModel = targetModel;
        return text;
      }
      return null;
    }
    await inspectHttpFailure(res, targetModel);
    return null;
  };

  for (let idx = 0; idx < modelsToTry.length; idx++) {
    const targetModel = modelsToTry[idx];
    if (!targetModel || triedModels.has(targetModel)) continue;
    triedModels.add(targetModel);
    if (signal?.aborted) {
      throw new DOMException("Aborted", "AbortError");
    }
    const genCfg = { ...baseGenConfig };
    if (targetModel.startsWith("gemini-2.5") || targetModel.startsWith("gemini-3")) {
      genCfg.thinkingConfig = { thinkingBudget: isDeepResearch ? 512 : 0 };
    }
    const bodyObj = {
      systemInstruction: { parts: [{ text: sysInstruction }] },
      contents,
      generationConfig: genCfg
    };
    const sseEndpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(targetModel)}:streamGenerateContent?alt=sse`;

    try {
      let res = await postGeminiWithTimeout(sseEndpoint, bodyObj);
      if (res.status === 400 && bodyObj.generationConfig.thinkingConfig) {
        delete bodyObj.generationConfig.thinkingConfig;
        res = await postGeminiWithTimeout(sseEndpoint, bodyObj);
      }

      if (res.ok && res.body) {
        const text = await consumeSseReader(res, onChunk, isAr, chunkTimeoutMs, signal);
        verifiedFastGeminiModel = targetModel;
        return text;
      }
      if (res.ok && !res.body) {
        const json = await res.json().catch(() => null);
        const directText = json ? extractTextFromGenerateJson(json) : "";
        if (directText) {
          onChunk(directText);
          verifiedFastGeminiModel = targetModel;
          return directText;
        }
      }

      const action = await inspectHttpFailure(res, targetModel);
      if (action === "fallback_non_stream") {
        await delayMs(150);
        const nonStreamText = await tryNonStreamingGenerate(targetModel, bodyObj);
        if (nonStreamText) return nonStreamText;
      }
    } catch (stepErr) {
      if (stepErr?.fatalAuth || signal?.aborted || stepErr?.name === "AbortError") {
        throw stepErr;
      }
      const msg = String(stepErr?.message || "");
      if (msg.startsWith("GEMINI_INLINE_ERROR:")) {
        lastErrorMsg = msg.replace("GEMINI_INLINE_ERROR:", "");
        continue;
      }
      if (msg === "REQUEST_TIMEOUT" || msg === "STREAM_CHUNK_TIMEOUT") {
        sawTimeout = true;
        if (msg === "STREAM_CHUNK_TIMEOUT") {
          try {
            const nonStreamText = await tryNonStreamingGenerate(targetModel, bodyObj);
            if (nonStreamText) return nonStreamText;
          } catch (fallbackErr) {
            if (fallbackErr?.fatalAuth || signal?.aborted || fallbackErr?.name === "AbortError") {
              throw fallbackErr;
            }
          }
        }
        lastErrorMsg = isAr
          ? "انتهت مهلة انتظار الرد من Gemini API، تحقق من سرعة الاتصال وأعد المحاولة."
          : "Gemini API request timed out. Check connection speed and retry.";
        continue;
      }
      if (msg === "EMPTY_SSE_STREAM") {
        try {
          const nonStreamText = await tryNonStreamingGenerate(targetModel, bodyObj);
          if (nonStreamText) return nonStreamText;
        } catch (fallbackErr) {
          if (fallbackErr?.fatalAuth || signal?.aborted || fallbackErr?.name === "AbortError") {
            throw fallbackErr;
          }
        }
        sawServerIssue = true;
        continue;
      }
      if (stepErr instanceof TypeError || /Failed to fetch|NetworkError|Load failed/i.test(msg)) {
        sawNetworkUnreachable = true;
        lastErrorMsg = isAr
          ? "تعذر الاتصال بخدمة Gemini API — تأكد من الإنترنت أو عدم حظر generativelanguage.googleapis.com."
          : "Network connection to Gemini API failed — check internet or content blockers.";
        continue;
      }
      throw stepErr;
    }
  }

  if (lastErrorMsg) {
    throw new Error(lastErrorMsg);
  }
  if (sawTimeout) {
    throw new Error(isAr ? "انتهت مهلة انتظار الرد من Gemini API، جرّب مجدداً." : "Gemini API request timed out. Please retry.");
  }
  if (sawNetworkUnreachable || sawRateLimit || sawServerIssue) {
    throw new Error(isAr ? "تعذر الوصول إلى خدمة Gemini API حالياً، جرّب مجدداً." : "Unable to reach Gemini API right now. Please retry.");
  }
  throw new Error(isAr ? "تعذر الوصول إلى خدمة Gemini API حالياً، جرّب مجدداً." : "Unable to reach Gemini API right now. Please retry.");
}

function buildOfflineBookSynthesis(prompt, bookHits, isDeepResearch, isAr) {
  if (bookHits.length === 0) {
    return isAr
      ? `مرحباً بك في **Ask Ramses**.\n\nسؤالك: *"${prompt}"*\n\n🔑 اضغط على **أضف مفتاحك المجاني (1.5M توكن)** لفتح Google AI Studio وإنشاء مفتاحك الشخصي (1.5 مليون توكن مجاناً يومياً على حسابك)، أو اسأل سؤالاً تاريخياً للبحث الفوري في الكتب المدمجة.`
      : `Welcome to **Ask Ramses**.\n\nYour prompt: *"${prompt}"*\n\n🔑 Tap **Add Free Personal Key (1.5M/day)** to create your own Google AI Studio key (1.5M daily tokens on your account), or ask an Egyptology question to search our indexed books locally.`;
  }

  const header = isDeepResearch
    ? (isAr ? `### 🔬 تقرير البحث العميق من الكتب (${bookHits.length} مصادر موثقة)\n\n` : `### 🔬 Book-First Deep Research Report (${bookHits.length} cited passages)\n\n`)
    : (isAr ? `### 📚 نتائج موثقة من مكتبة Ask Ramses\n\n` : `### 📚 Verified Results from Ask Ramses Archive\n\n`);

  const summaryBullets = bookHits.slice(0, isDeepResearch ? 8 : 3).map((b) =>
    `- **${b.bookTitle} (${b.pageRange})** — *${b.title}*: ${b.content}`
  ).join("\n\n");

  let table = "";
  if (isDeepResearch) {
    const rows = bookHits.slice(0, 6).map((b) =>
      `| ${b.bookTitle.slice(0, 32)} | ${b.pageRange} | ${b.title.slice(0, 36)} |`
    ).join("\n");
    table = isAr
      ? `\n\n| المرجع / الكتاب | الصفحة | المحور |\n|---|---|---|\n${rows}\n`
      : `\n\n| Book Title | Page | Topic |\n|---|---|---|\n${rows}\n`;
  }

  return `${header}${summaryBullets}${table}\n\n${isAr ? "🔑 أضف مفتاح Google AI Studio الشخصي عبر زر (👤) للحصول على ردود Gemini كاملة بحصة 1.5M توكن يومياً على حسابك." : "🔑 Add your personal Google AI Studio key via (👤) for live Gemini generation on your 1.5M daily personal quota."}`;
}

// =========================================================================
// Safe Markdown & Table Renderer
// =========================================================================
function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function renderMarkdownSafe(md) {
  const lines = String(md || "").split("\n");
  let html = "";
  let inTable = false;
  let tableHeaderDone = false;

  const flushTable = () => {
    if (inTable) {
      html += "</tbody></table></div>";
      inTable = false;
      tableHeaderDone = false;
    }
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (line.startsWith("|") && line.endsWith("|")) {
      const cells = line.slice(1, -1).split("|").map((c) => c.trim());
      if (cells.every((c) => /^[-:]+$/.test(c))) continue;
      if (!inTable) {
        html += `<div class="md-table-wrap"><table class="md-table"><thead><tr>${cells.map((c) => `<th>${formatInline(c)}</th>`).join("")}</tr></thead><tbody>`;
        inTable = true;
        tableHeaderDone = true;
      } else if (tableHeaderDone) {
        html += `<tr>${cells.map((c) => `<td>${formatInline(c)}</td>`).join("")}</tr>`;
      }
      continue;
    }
    flushTable();
    if (line.startsWith("### ")) {
      html += `<h4 style="margin:6px 0;color:var(--accent-primary)">${formatInline(line.slice(4))}</h4>`;
    } else if (line.startsWith("## ")) {
      html += `<h3 style="margin:8px 0;color:var(--accent-primary)">${formatInline(line.slice(3))}</h3>`;
    } else if (line.startsWith("- ")) {
      html += `<div style="margin:4px 0;padding-inline-start:10px">• ${formatInline(line.slice(2))}</div>`;
    } else if (line.length === 0) {
      html += "<div style='height:6px'></div>";
    } else {
      html += `<div>${formatInline(line)}</div>`;
    }
  }
  flushTable();
  return html;
}

function formatInline(text) {
  let safe = escapeHtml(text);
  safe = safe.replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>");
  safe = safe.replace(/\*(.+?)\*/g, "<em>$1</em>");
  safe = safe.replace(/`(.+?)`/g, "<code style='padding:1px 5px;border-radius:6px;background:rgba(128,128,128,0.2)'>$1</code>");
  return safe;
}

// =========================================================================
// Session Mutations & Persistence Helpers
// =========================================================================
let pendingStreamRender = null;
let streamRafId = 0;

function flushStreamDomRender() {
  streamRafId = 0;
  if (!pendingStreamRender) return;
  const { sid, msgId, text } = pendingStreamRender;
  pendingStreamRender = null;
  if (sid !== state.currentSessionId) return;

  const targetEls = document.querySelectorAll(`[data-msg-id="${msgId}"] .msg-markdown-body`);
  if (targetEls.length > 0) {
    const rendered = renderMarkdownSafe(text);
    targetEls.forEach((el) => { el.innerHTML = rendered; });
    const scroller = document.getElementById("chatScrollArea");
    if (autoFollowWebScroll && scroller) {
      scroller.scrollTop = scroller.scrollHeight;
    }
    const dScroller = document.getElementById("desktopChatScroll");
    if (autoFollowWebScroll && dScroller) {
      dScroller.scrollTop = dScroller.scrollHeight;
    }
    updateScrollToBottomVisibility();
  } else {
    renderMessages();
  }
}

function appendMessageToSession(sid, msg, newTitleIfDefault = null) {
  const arr = state.messagesBySession[sid] || [];
  arr.push(msg);
  state.messagesBySession[sid] = arr;

  const sess = state.sessions.find((s) => s.id === sid);
  if (sess) {
    sess.updatedAt = msg.timestamp || Date.now();
    if (newTitleIfDefault && (sess.title === "محادثة جديدة" || sess.title === "New Chat")) {
      sess.title = newTitleIfDefault;
    }
  }
  saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
  saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
  if (sid === state.currentSessionId) {
    appendSingleMessageDom(msg);
  }
  renderRecentList();
}

function updateMessageText(sid, msgId, newText, persistNow = true, markError = false) {
  const arr = state.messagesBySession[sid] || [];
  const target = arr.find((m) => m.id === msgId);
  if (!target) return;
  target.text = newText;
  if (markError) target.isError = true;
  if (persistNow) {
    saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
  }
  if (sid !== state.currentSessionId) return;

  const targetEl = document.querySelector(`[data-msg-id="${msgId}"] .msg-markdown-body`);
  if (!targetEl) {
    renderMessages();
    return;
  }

  pendingStreamRender = { sid, msgId, text: newText };
  if (persistNow) {
    if (streamRafId && typeof cancelAnimationFrame === "function") {
      cancelAnimationFrame(streamRafId);
      streamRafId = 0;
    }
    flushStreamDomRender();
  } else if (!streamRafId) {
    if (typeof requestAnimationFrame === "function") {
      streamRafId = requestAnimationFrame(flushStreamDomRender);
    } else {
      flushStreamDomRender();
    }
  }
}

function updateMessageFetchedImage(sid, msgId, imgResult) {
  const arr = state.messagesBySession[sid] || [];
  const target = arr.find((m) => m.id === msgId);
  if (!target || !imgResult?.imageUrl) return;
  target.fetchedImageUrl = imgResult.imageUrl;
  target.fetchedImageTitle = imgResult.title || "";
  target.fetchedImagePageUrl = imgResult.pageUrl || "";
  target.fetchedImageSource = imgResult.sourceName || "";
  saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
  if (sid === state.currentSessionId) {
    renderMessages();
  }
}

function renderSourcesChipsHtml(sources) {
  return (sources || []).slice(0, 10).map((s) => {
    const uri = String(s?.uri || "").trim();
    if (/^https?:\/\//i.test(uri)) {
      return `<a class="source-chip source-chip-link" href="${escapeHtml(uri)}" target="_blank" rel="noopener noreferrer">${escapeHtml(s.title)} ↗</a>`;
    }
    return `<span class="source-chip">📖 ${escapeHtml(s.title)}</span>`;
  }).join("");
}

function updateMessageSources(sid, msgId, sources) {
  const arr = state.messagesBySession[sid] || [];
  const target = arr.find((m) => m.id === msgId);
  if (target) {
    target.groundingSources = sources;
    saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
    if (sid === state.currentSessionId) {
      const bubbles = document.querySelectorAll(`[data-msg-id="${msgId}"] .msg-bubble`);
      if (bubbles.length > 0 && sources && sources.length > 0) {
        const isAr = state.lang === "ar";
        const chipsHtml = `<div class="sources-title">${isAr ? "المصادر والمراجع:" : "Sources & Citations:"}</div><div class="sources-chips">${renderSourcesChipsHtml(sources)}</div>`;
        bubbles.forEach((bubble) => {
          let srcBox = bubble.querySelector(".sources-box");
          if (!srcBox) {
            srcBox = document.createElement("div");
            srcBox.className = "sources-box";
            const actionsEl = bubble.querySelector(".msg-actions");
            bubble.insertBefore(srcBox, actionsEl || null);
          }
          srcBox.innerHTML = chipsHtml;
        });
      } else {
        renderMessages();
      }
    }
  }
}

// =========================================================================
// Notifications & Web Permissions
// =========================================================================
async function checkPermissionsStatus() {
  const notifEl = document.getElementById("permNotifBadge");
  const micEl = document.getElementById("permMicBadge");
  const isAr = state.lang === "ar";

  if (notifEl) {
    if ("Notification" in window) {
      const p = Notification.permission;
      notifEl.textContent = p === "granted" ? (isAr ? "مسموح" : "Granted")
        : p === "denied" ? (isAr ? "مرفوض" : "Blocked") : (isAr ? "بحاجة لموافقة" : "Ask");
      notifEl.className = `perm-badge ${p === "granted" ? "granted" : p === "denied" ? "denied" : ""}`;
    } else {
      notifEl.textContent = isAr ? "غير مدعوم" : "N/A";
    }
  }

  try {
    if (navigator.permissions?.query) {
      const res = await navigator.permissions.query({ name: "microphone" });
      state.micPermissionState = res.state;
      res.onchange = () => checkPermissionsStatus();
    }
  } catch {}

  if (micEl) {
    const m = state.micPermissionState;
    micEl.textContent = m === "granted" ? (isAr ? "مسموح" : "Granted")
      : m === "denied" ? (isAr ? "مرفوض" : "Blocked") : (isAr ? "عند الاستخدام" : "On Demand");
    micEl.className = `perm-badge ${m === "granted" ? "granted" : m === "denied" ? "denied" : ""}`;
  }

  if (typeof window.__refreshDesktopDrawer === "function") {
    window.__refreshDesktopDrawer();
  }
}

async function requestAllWebPermissions() {
  const isAr = state.lang === "ar";
  if ("Notification" in window && Notification.permission !== "granted") {
    await Notification.requestPermission();
  }
  if (navigator.mediaDevices?.getUserMedia) {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      stream.getTracks().forEach((t) => t.stop());
      state.micPermissionState = "granted";
    } catch {
      state.micPermissionState = "denied";
    }
  }
  await checkPermissionsStatus();
  showDynamicIsland(
    isAr ? "🛡️ تم تحديث الصلاحيات" : "🛡️ Permissions Updated",
    isAr ? "تم فحص صلاحيات الإشعارات والميكروفون والتخزين المحلي." : "Notification, microphone, and storage permissions verified."
  );
}

async function dispatchWebNotification(title, body) {
  showDynamicIsland(title, body);
  if (!("Notification" in window) || Notification.permission !== "granted") return false;
  try {
    const reg = await navigator.serviceWorker?.getRegistration();
    if (reg) {
      await reg.showNotification(title, {
        body,
        icon: "./icons/icon-192.png",
        badge: "./icons/icon-192.png"
      });
    } else {
      new Notification(title, { body, icon: "./icons/icon-192.png" });
    }
    return true;
  } catch {
    return false;
  }
}

function maybeTriggerDailyWisdomOnVisit() {
  if (!state.notifEnabled || !state.dailyWisdom) return;
  const today = new Date().toISOString().slice(0, 10);
  if (safeGetStorage(STORAGE_KEYS.LAST_WISDOM_DAY) === today) return;
  safeSetStorage(STORAGE_KEYS.LAST_WISDOM_DAY, today);
  const pool = state.lang === "ar" ? WISDOMS_AR : WISDOMS_EN;
  const wisdom = pool[new Date().getDate() % pool.length];
  dispatchWebNotification(
    state.lang === "ar" ? "🏛️ حكمة رمسيس اليومية" : "🏛️ Daily Royal Wisdom",
    wisdom
  );
}

let bannerTimer = null;
function showDynamicIsland(title, msg) {
  const el = document.getElementById("inAppBanner");
  document.getElementById("inAppBannerTitle").textContent = title;
  document.getElementById("inAppBannerMsg").textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(bannerTimer);
  bannerTimer = setTimeout(() => el.classList.add("hidden"), 4200);
}

// =========================================================================
// Speech Recognition & Speech Synthesis (Voice I/O)
// =========================================================================
async function ensureMicAccess() {
  const isAr = state.lang === "ar";
  if (navigator.mediaDevices?.getUserMedia) {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      stream.getTracks().forEach((t) => t.stop());
      state.micPermissionState = "granted";
      checkPermissionsStatus();
      return true;
    } catch {
      state.micPermissionState = "denied";
      checkPermissionsStatus();
      showDynamicIsland(
        "🎙️",
        isAr ? "يرجى السماح بصلاحية الميكروفون من إعدادات المتصفح" : "Please allow microphone access in browser settings"
      );
      return false;
    }
  }
  return true;
}

let activeRecognition = null;
function setMicButtonsRecordingState(isRec) {
  const mobileBtn = document.getElementById("micVoiceBtn");
  const desktopBtn = document.getElementById("desktopMicBtn");
  if (mobileBtn) {
    mobileBtn.classList.toggle("listening", isRec);
    mobileBtn.setAttribute("aria-pressed", String(isRec));
  }
  if (desktopBtn) {
    desktopBtn.classList.toggle("listening", isRec);
    desktopBtn.classList.toggle("recording", isRec);
    desktopBtn.setAttribute("aria-pressed", String(isRec));
    desktopBtn.textContent = isRec ? "■" : "🎙";
  }
}

async function toggleVoiceInput() {
  const isAr = state.lang === "ar";
  const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SpeechRec) {
    showDynamicIsland("🎙️", isAr ? "متصفحك لا يدعم الإملاء الصوتي المباشر" : "Speech recognition not supported in this browser");
    return;
  }
  if (activeRecognition) {
    activeRecognition.stop();
    activeRecognition = null;
    setMicButtonsRecordingState(false);
    return;
  }
  const hasMic = await ensureMicAccess();
  if (!hasMic) return;

  const rec = new SpeechRec();
  rec.lang = isAr ? "ar-EG" : "en-US";
  rec.interimResults = true;
  rec.onresult = (e) => {
    const transcript = Array.from(e.results).map((r) => r[0].transcript).join("");
    const mobInp = document.getElementById("chatInput");
    const deskInp = document.getElementById("desktopMessageInput");
    if (mobInp) mobInp.value = transcript;
    if (deskInp) deskInp.value = transcript;
  };
  rec.onend = () => {
    setMicButtonsRecordingState(false);
    activeRecognition = null;
    checkPermissionsStatus();
  };
  rec.onerror = (ev) => {
    setMicButtonsRecordingState(false);
    activeRecognition = null;
    if (ev?.error === "not-allowed" || ev?.error === "service-not-allowed") {
      showDynamicIsland("🎙️", isAr ? "تم رفض إذن الميكروفون" : "Microphone permission denied");
    }
  };
  activeRecognition = rec;
  setMicButtonsRecordingState(true);
  rec.start();
}

let cachedVoices = [];
function refreshTtsVoices() {
  if (!("speechSynthesis" in window) || typeof window.speechSynthesis.getVoices !== "function") return;
  cachedVoices = window.speechSynthesis.getVoices() || [];
}
if (typeof window !== "undefined" && "speechSynthesis" in window) {
  refreshTtsVoices();
  if ("onvoiceschanged" in window.speechSynthesis) {
    window.speechSynthesis.onvoiceschanged = refreshTtsVoices;
  }
}

let activeUtterances = [];
let ttsQueue = [];
let ttsCurrentItem = null;
let ttsDispatchTimer = null;
let ttsCurrentSegTimer = null;
let ttsLastCancelAt = 0;
let speechSessionSeq = 0;
let speechKeepAliveTimer = null;
let speechUnlockedByGesture = false;
let activeSpeakingMessageId = null;

function syncChatSpeakButtonsUi() {
  if (typeof document === "undefined") return;
  document.querySelectorAll(".speak-act").forEach((btn) => {
    const isThis = Boolean(activeSpeakingMessageId && btn.dataset.msgId === activeSpeakingMessageId);
    btn.classList.toggle("active", isThis);
    btn.setAttribute("aria-pressed", String(isThis));
  });
}

function detectSpeechIsArabic(text) {
  const arMatches = String(text || "").match(/[\u0600-\u06FF]/g);
  const enMatches = String(text || "").match(/[A-Za-z]/g);
  const arCount = arMatches ? arMatches.length : 0;
  const enCount = enMatches ? enMatches.length : 0;
  if (arCount > 0 && enCount === 0) return true;
  if (enCount > 0 && arCount === 0) return false;
  if (arCount > 0 || enCount > 0) return arCount >= enCount;
  return state.lang === "ar";
}

function unlockSpeechSynthesisSync(fromGesture = false) {
  if (!("speechSynthesis" in window)) return;
  try {
    refreshTtsVoices();
    const synth = window.speechSynthesis;
    if (synth.paused) synth.resume();
    if (fromGesture && !speechUnlockedByGesture && !synth.speaking && !synth.pending && !ttsCurrentItem && ttsQueue.length === 0) {
      const prime = new SpeechSynthesisUtterance(" ");
      prime.volume = 0;
      prime.rate = 10;
      prime.lang = state.lang === "ar" ? "ar-EG" : "en-US";
      synth.speak(prime);
      speechUnlockedByGesture = true;
    }
  } catch {}
}

function stopAllSpeech() {
  speechSessionSeq++;
  ttsQueue = [];
  ttsCurrentItem = null;
  activeSpeakingMessageId = null;
  if (ttsDispatchTimer) { clearTimeout(ttsDispatchTimer); ttsDispatchTimer = null; }
  if (ttsCurrentSegTimer) { clearTimeout(ttsCurrentSegTimer); ttsCurrentSegTimer = null; }
  if (speechKeepAliveTimer) { clearInterval(speechKeepAliveTimer); speechKeepAliveTimer = null; }
  activeUtterances = [];
  syncChatSpeakButtonsUi();
  if ("speechSynthesis" in window) {
    try {
      const synth = window.speechSynthesis;
      if (synth.speaking || synth.pending || synth.paused) {
        synth.cancel();
        ttsLastCancelAt = Date.now();
      }
    } catch {}
  }
}

function pickBestNaturalVoice(isAr, voiceGender, preferLocal = true) {
  if (!cachedVoices.length) refreshTtsVoices();
  const langPrefix = isAr ? "ar" : "en";
  const matchingLang = cachedVoices.filter((v) => (v.lang || "").toLowerCase().startsWith(langPrefix));
  if (!matchingLang.length) return null;

  const online = typeof navigator === "undefined" || navigator.onLine !== false;
  const localOnly = matchingLang.filter((v) => v.localService);
  const candidates = localOnly.length ? localOnly : (online ? matchingLang : []);
  if (!candidates.length) return null;

  const isFemale = voiceGender === "FEMALE";
  const femaleHints = ["salma", "hoda", "laila", "amira", "zeina", "rana", "maryam", "aria", "jenny", "ava", "samantha", "female", "woman", "natural"];
  const maleHints = ["shakir", "hamed", "maged", "tarik", "omar", "naayf", "guy", "andrew", "daniel", "male", "man", "natural"];
  const preferredHints = isFemale ? femaleHints : maleHints;

  let best = null;
  let bestScore = -1;
  for (const v of candidates) {
    const name = `${v.name || ""} ${v.voiceURI || ""}`.toLowerCase();
    let score = 0;
    if (preferLocal && v.localService) score += 25;
    if (name.includes("natural") || name.includes("neural")) score += 4;
    if (isAr && (v.lang || "").toLowerCase().includes("eg")) score += 4;
    if (!isAr && (v.lang || "").toLowerCase().includes("us")) score += 3;
    for (const h of preferredHints) {
      if (name.includes(h)) score += 3;
    }
    if (score > bestScore) {
      bestScore = score;
      best = v;
    }
  }
  return best || candidates[0];
}

function splitTextForSpeech(cleanText) {
  const rawChunks = cleanText
    .split(/(?<=[.!?؟،\n])\s+/)
    .map((s) => s.trim())
    .filter(Boolean);
  const merged = [];
  let buf = "";
  for (const part of rawChunks) {
    if ((buf + " " + part).length <= 165) {
      buf = buf ? `${buf} ${part}` : part;
    } else {
      if (buf) merged.push(buf);
      buf = part.slice(0, 180);
    }
  }
  if (buf) merged.push(buf);
  return merged.length ? merged : [cleanText.slice(0, 180)];
}

function cleanSpeechText(text) {
  return String(text || "")
    .replace(/```[\s\S]*?```/g, " ")
    .replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
    .replace(/https?:\/\/\S+/gi, " ")
    .replace(/[\uD83C-\uDBFF][\uDC00-\uDFFF]/g, " ")
    .replace(/[\uFE0E\uFE0F\u200D]/g, "")
    .replace(/[#*_`>|~•★]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function pumpTtsQueue(fromGesture = false) {
  if (!("speechSynthesis" in window)) return;
  if (ttsCurrentItem || ttsDispatchTimer) return;

  const synth = window.speechSynthesis;
  while (ttsQueue.length && ttsQueue[0].seq !== speechSessionSeq) {
    ttsQueue.shift();
  }
  if (!ttsQueue.length) {
    activeSpeakingMessageId = null;
    syncChatSpeakButtonsUi();
    if (speechKeepAliveTimer) { clearInterval(speechKeepAliveTimer); speechKeepAliveTimer = null; }
    setTimeout(() => {
      if (!ttsCurrentItem && !ttsQueue.length && !synth.speaking && !synth.pending) {
        playRamsesAnimation(["Idle_Normal", "Idle"], { loop: true });
      }
    }, 80);
    return;
  }

  const sinceCancel = Date.now() - ttsLastCancelAt;
  if (!fromGesture && sinceCancel < 70) {
    ttsDispatchTimer = setTimeout(() => {
      ttsDispatchTimer = null;
      pumpTtsQueue(false);
    }, 70 - sinceCancel);
    return;
  }

  const item = ttsQueue.shift();
  if (item.seq !== speechSessionSeq) {
    pumpTtsQueue(fromGesture);
    return;
  }

  ttsCurrentItem = item;
  const isAr = item.isAr;
  const selectedVoice = item.useDefaultVoice ? null : pickBestNaturalVoice(isAr, state.voiceGender, true);
  playRamsesAnimation(["Explain_Storytelling", "Explain_OpenHands", "Explain_Teacher"], { loop: true });

  try {
    if (synth.paused) synth.resume();
  } catch {}

  if (!speechKeepAliveTimer) {
    speechKeepAliveTimer = setInterval(() => {
      if (!ttsCurrentItem && !ttsQueue.length && !synth.speaking && !synth.pending) {
        clearInterval(speechKeepAliveTimer);
        speechKeepAliveTimer = null;
        return;
      }
      try {
        if (synth.paused) synth.resume();
      } catch {}
    }, 2800);
  }

  const utt = new SpeechSynthesisUtterance(item.seg);
  utt.lang = selectedVoice?.lang || (isAr ? "ar-EG" : "en-US");
  if (selectedVoice) utt.voice = selectedVoice;
  utt.rate = isAr ? 1.04 : 1.05;
  utt.pitch = state.voiceGender === "FEMALE" ? 1.08 : 0.92;
  utt.volume = 1;
  activeUtterances.push(utt);

  let started = false;
  let settled = false;
  let startWatchdog = null;

  const settleCurrent = (skipCallback = false) => {
    if (settled) return;
    settled = true;
    if (startWatchdog) { clearTimeout(startWatchdog); startWatchdog = null; }
    if (ttsCurrentSegTimer) { clearTimeout(ttsCurrentSegTimer); ttsCurrentSegTimer = null; }
    const pos = activeUtterances.indexOf(utt);
    if (pos >= 0) activeUtterances.splice(pos, 1);
    if (ttsCurrentItem === item) ttsCurrentItem = null;

    if (!skipCallback && item.seq === speechSessionSeq && item.isLastOfBatch) {
      activeSpeakingMessageId = null;
      syncChatSpeakButtonsUi();
      if (typeof item.onEnd === "function") {
        try { item.onEnd(); } catch {}
      }
    }
    pumpTtsQueue(false);
  };

  startWatchdog = setTimeout(() => {
    if (started || settled || item.seq !== speechSessionSeq) return;
    if (selectedVoice && !item.useDefaultVoice) {
      try {
        synth.cancel();
        ttsLastCancelAt = Date.now();
      } catch {}
      ttsQueue.unshift({ ...item, useDefaultVoice: true });
      settleCurrent(true);
      return;
    }
    if (!synth.speaking && !synth.pending) {
      settleCurrent(false);
    }
  }, 950);

  // Unconditional wall-clock cap prevents Chrome stuck synth.pending from freezing Live Call
  const maxSegMs = Math.max(9500, Math.min(28000, item.seg.length * 145 + 3500));
  ttsCurrentSegTimer = setTimeout(() => {
    if (!settled) {
      try {
        if (item.seq === speechSessionSeq && (synth.speaking || synth.pending)) {
          synth.cancel();
          ttsLastCancelAt = Date.now();
        }
      } catch {}
      settleCurrent(false);
    }
  }, maxSegMs);

  utt.onstart = () => {
    started = true;
    if (startWatchdog) { clearTimeout(startWatchdog); startWatchdog = null; }
    if (item.seq === speechSessionSeq && item.isFirstOfBatch && typeof item.onStart === "function") {
      try { item.onStart(); } catch {}
    }
  };
  utt.onend = () => settleCurrent(false);
  utt.onerror = (ev) => {
    if (!started && (selectedVoice || !item.useDefaultVoice) && !item.retriedLocale && item.seq === speechSessionSeq) {
      try {
        synth.cancel();
        ttsLastCancelAt = Date.now();
      } catch {}
      ttsQueue.unshift({ ...item, useDefaultVoice: true, retriedLocale: true });
      settleCurrent(true);
      return;
    }
    settleCurrent(false);
  };

  try {
    synth.speak(utt);
  } catch {
    settleCurrent(false);
  }
}

function speakText(text, options = {}) {
  const { onStart = null, onEnd = null, queue = false, fromGesture = false, messageId = null } = options;
  if (!("speechSynthesis" in window)) {
    if (typeof onEnd === "function") onEnd();
    return;
  }
  const clean = cleanSpeechText(text);
  if (!clean) {
    if (typeof onEnd === "function") onEnd();
    return;
  }

  if (!queue) {
    speechSessionSeq++;
    ttsQueue = [];
    ttsCurrentItem = null;
    if (ttsDispatchTimer) { clearTimeout(ttsDispatchTimer); ttsDispatchTimer = null; }
    if (ttsCurrentSegTimer) { clearTimeout(ttsCurrentSegTimer); ttsCurrentSegTimer = null; }
    if (speechKeepAliveTimer) { clearInterval(speechKeepAliveTimer); speechKeepAliveTimer = null; }
    activeUtterances = [];
    try {
      const synth = window.speechSynthesis;
      if (synth.paused) synth.resume();
      if (synth.speaking || synth.pending) {
        synth.cancel();
        if (!fromGesture) ttsLastCancelAt = Date.now();
      }
    } catch {}
  }

  refreshTtsVoices();
  speechUnlockedByGesture = true;
  activeSpeakingMessageId = messageId || null;
  syncChatSpeakButtonsUi();

  const isAr = detectSpeechIsArabic(clean);
  const seq = speechSessionSeq;
  const segments = splitTextForSpeech(clean.slice(0, 1600));
  segments.forEach((seg, idx) => {
    ttsQueue.push({
      seg,
      isAr,
      seq,
      isFirstOfBatch: idx === 0,
      isLastOfBatch: idx === segments.length - 1,
      useDefaultVoice: false,
      retriedLocale: false,
      onStart,
      onEnd
    });
  });
  pumpTtsQueue(fromGesture);
}

// =========================================================================
// Personal Google AI Studio API Key (1.5M/day) & Optional Cloud History Sync
// =========================================================================
let __firebaseInitPromise = null;

function initFirebaseWebOptional() {
  if (__firebaseInitPromise) return __firebaseInitPromise;
  __firebaseInitPromise = (async () => {
    try {
      const [{ initializeApp, getApps }, authMod, fsMod] = await Promise.all([
        import("https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js"),
        import("https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js"),
        import("https://www.gstatic.com/firebasejs/11.10.0/firebase-firestore.js")
      ]);

      const existingApps = typeof getApps === "function" ? getApps() : [];
      const primaryApp = existingApps.find((a) => a.name === "[DEFAULT]") || initializeApp(FIREBASE_CONFIG);
      const webApp = existingApps.find((a) => a.name === "oauthWeb") || initializeApp(OAUTH_FIREBASE_CONFIG, "oauthWeb");

      const primaryAuth = authMod.getAuth(primaryApp);
      const webAuth = authMod.getAuth(webApp);
      const primaryDb = fsMod.getFirestore(primaryApp, FIRESTORE_DB_ID);
      const webDb = fsMod.getFirestore(webApp);

      const host = typeof window !== "undefined" ? (window.location?.hostname || "").toLowerCase() : "";
      const preferPrimary = host.startsWith(FIREBASE_CONFIG.projectId);
      const activeAuth = preferPrimary ? primaryAuth : webAuth;

      state.firebaseHandles = {
        auth: activeAuth,
        primaryAuth,
        webAuth,
        authMod,
        db: preferPrimary ? primaryDb : webDb,
        primaryDb,
        webDb,
        fsMod
      };

      const handleRedirectFor = (authInst, targetDb) => {
        authMod.getRedirectResult(authInst)
          .then((res) => {
            if (res?.user) {
              state.firebaseUser = res.user;
              state.firebaseHandles.auth = authInst;
              state.firebaseHandles.db = targetDb;
              const isAr = state.lang === "ar";
              renderAuthStatus();
              renderWebWidgetsHub();
              showDynamicIsland(
                "☁️ Cloud Sync",
                isAr ? "تم تسجيل الدخول بحساب Google لمزامنة المحادثات" : "Signed in with Google for cloud history sync"
              );
            }
          })
          .catch((err) => {
            if (err?.code && err.code !== "auth/null-user") {
              console.warn("Firebase redirect result warning:", err.code, err.message);
            }
          });
      };
      handleRedirectFor(webAuth, webDb);
      handleRedirectFor(primaryAuth, primaryDb);

      const bindAuthObserver = (authInst, targetDb) => {
        authMod.onAuthStateChanged(authInst, async (user) => {
          if (user) {
            state.firebaseUser = user;
            if (state.firebaseHandles) {
              state.firebaseHandles.auth = authInst;
              state.firebaseHandles.db = targetDb;
            }
            renderAuthStatus();
            renderWebWidgetsHub();
            await upsertUserProfileToFirebase(user);
            await pullFirestoreSessions(user.uid);
            for (const s of state.sessions.slice(0, 6)) {
              if ((state.messagesBySession[s.id] || []).length > 0) {
                await persistSessionSnapshotToFirebase(s.id);
              }
            }
          } else if (state.firebaseHandles?.auth === authInst) {
            state.firebaseUser = null;
            renderAuthStatus();
            renderWebWidgetsHub();
          }
        });
      };
      bindAuthObserver(webAuth, webDb);
      bindAuthObserver(primaryAuth, primaryDb);

      renderAuthStatus();
      return state.firebaseHandles;
    } catch (e) {
      console.warn("Firebase Web SDK offline fallback:", e);
      __firebaseInitPromise = null;
      return null;
    }
  })();
  return __firebaseInitPromise;
}

async function replayPendingGuestPromptIfAny() {
  const pending = state.pendingGuestPrompt;
  if (!pending || state.isGenerating || !hasValidPersonalApiKey()) return;
  state.pendingGuestPrompt = null;
  if (pending.attachedImg) {
    state.attachedImageDataUrl = pending.attachedImg;
    state.attachedImageMime = pending.attachedMime || "image/jpeg";
  }
  state.deepResearchMode = Boolean(pending.isDeepResearch);
  await sendMessage(pending.prompt);
}

function savePersonalApiKey(rawInput) {
  const isAr = state.lang === "ar";
  const cleaned = extractGeminiApiKey(rawInput);
  if (!cleaned) {
    showDynamicIsland(
      "⚠️ API Key",
      isAr ? "يرجى إدخال مفتاح Google AI Studio صالح يبدأ بـ AIza" : "Please enter a valid Google AI Studio key (starts with AIza)"
    );
    return false;
  }
  state.geminiApiKey = cleaned;
  safeSetStorage(STORAGE_KEYS.GEMINI_KEY, cleaned);
  renderAuthStatus();
  renderMessages();
  renderWebWidgetsHub();
  if (!document.getElementById("accountApiModal")?.classList.contains("hidden")) {
    closeAllModals();
  }
  showDynamicIsland(
    "🔑 Google AI Studio",
    isAr ? "تم تفعيل مفتاحك الشخصي (1.5M توكن يومياً على حسابك)" : "Personal AI Studio key active (1.5M tokens/day)"
  );
  replayPendingGuestPromptIfAny();
  return true;
}

function clearPersonalApiKey() {
  const isAr = state.lang === "ar";
  state.geminiApiKey = "";
  safeRemoveStorage(STORAGE_KEYS.GEMINI_KEY);
  const input = document.getElementById("apiKeyInput");
  if (input) input.value = "";
  renderAuthStatus();
  renderMessages();
  renderWebWidgetsHub();
  showDynamicIsland("🗑️", isAr ? "تم مسح المفتاح الشخصي" : "Personal API key cleared");
}

async function autoPastePersonalApiKeyFromClipboard() {
  const isAr = state.lang === "ar";
  try {
    if (!navigator.clipboard?.readText) {
      openModal("accountApiModal");
      document.getElementById("apiKeyInput")?.focus();
      return false;
    }
    const clipText = await navigator.clipboard.readText();
    const extracted = extractGeminiApiKey(clipText);
    if (extracted) {
      return savePersonalApiKey(extracted);
    }
    openModal("accountApiModal");
    showDynamicIsland(
      "📋",
      isAr ? "انسخ المفتاح من Google AI Studio أولاً ثم اضغط لصق" : "Copy your key from Google AI Studio first, then click Auto-Paste"
    );
    return false;
  } catch {
    openModal("accountApiModal");
    document.getElementById("apiKeyInput")?.focus();
    return false;
  }
}

async function signInWithGoogleWeb() {
  const isAr = state.lang === "ar";
  if (typeof window !== "undefined" && window.location?.protocol === "file:") {
    showDynamicIsland(
      "⚠️ Cloud Sync",
      isAr
        ? "تسجيل دخول Google يتطلب فتح الموقع عبر HTTPS (وليس ملف file:// محلي). يمكنك استخدام مفتاح Google AI Studio مباشرة."
        : "Google Sign-In requires HTTPS/HTTP origin (not file://). You can still paste your AI Studio key directly."
    );
    return;
  }

  let handles = state.firebaseHandles;
  if (!handles) {
    handles = await initFirebaseWebOptional();
  }
  if (!handles?.authMod || (!handles?.webAuth && !handles?.primaryAuth && !handles?.auth)) {
    showDynamicIsland(
      "⚠️ Cloud Sync",
      isAr ? "خدمة مزامنة Google غير متاحة حالياً — تحقق من الاتصال بالإنترنت." : "Google cloud sync unavailable offline."
    );
    return;
  }

  const { authMod } = handles;
  const host = typeof window !== "undefined" ? (window.location?.hostname || "").toLowerCase() : "";
  const isAiStudioPreviewHost = host.endsWith(".run.app") || host === "localhost" || host === "127.0.0.1";
  const authQueue = [];
  if (isAiStudioPreviewHost) {
    if (handles.webAuth) authQueue.push({ auth: handles.webAuth, db: handles.webDb, projectId: OAUTH_FIREBASE_CONFIG.projectId });
    if (handles.primaryAuth) authQueue.push({ auth: handles.primaryAuth, db: handles.primaryDb, projectId: FIREBASE_CONFIG.projectId });
  } else {
    if (handles.primaryAuth) authQueue.push({ auth: handles.primaryAuth, db: handles.primaryDb, projectId: FIREBASE_CONFIG.projectId });
    if (handles.webAuth) authQueue.push({ auth: handles.webAuth, db: handles.webDb, projectId: OAUTH_FIREBASE_CONFIG.projectId });
  }
  if (authQueue.length === 0 && handles.auth) {
    authQueue.push({ auth: handles.auth, db: handles.db, projectId: FIREBASE_CONFIG.projectId });
  }

  const createProvider = () => {
    const provider = new authMod.GoogleAuthProvider();
    provider.addScope("email");
    provider.addScope("profile");
    provider.setCustomParameters({ prompt: "select_account" });
    return provider;
  };

  let lastErr = null;
  let lastProject = authQueue[0]?.projectId || FIREBASE_CONFIG.projectId;
  for (const target of authQueue) {
    lastProject = target.projectId;
    const provider = createProvider();
    try {
      const cred = await authMod.signInWithPopup(target.auth, provider);
      handles.auth = target.auth;
      handles.db = target.db || handles.db;
      if (cred?.user) state.firebaseUser = cred.user;
      renderAuthStatus();
      renderWebWidgetsHub();
      showDynamicIsland(
        "☁️ Cloud Sync",
        isAr ? "تم تسجيل الدخول بحساب Google لمزامنة المحادثات" : "Signed in with Google for cloud history sync"
      );
      return;
    } catch (e) {
      lastErr = e;
      const code = e?.code || "";
      if (code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request") {
        return;
      }
      if (code === "auth/popup-blocked") {
        try {
          await authMod.signInWithRedirect(target.auth, provider);
          return;
        } catch (redirErr) {
          lastErr = redirErr;
        }
      }
      const canTryNextProject =
        code === "auth/unauthorized-domain" ||
        code === "auth/configuration-not-found" ||
        code === "auth/operation-not-allowed" ||
        code === "auth/invalid-api-key" ||
        code === "auth/api-key-not-valid" ||
        code === "auth/internal-error" ||
        code === "auth/operation-not-supported-in-this-environment";
      if (!canTryNextProject) {
        break;
      }
    }
  }

  const finalCode = lastErr?.code || "";
  const statusEl = typeof document !== "undefined" ? document.getElementById("webAuthStatusText") : null;
  if (finalCode === "auth/unauthorized-domain") {
    const displayHost = host || "current domain";
    const domainMsg = isAr
      ? `لتفعيل مزامنة Google على (${displayHost}) أضفه في Firebase Console ← Auth ← Settings ← Authorized domains (${FIREBASE_CONFIG.projectId}).`
      : `Add (${displayHost}) in Firebase Console -> Auth -> Settings -> Authorized domains (${FIREBASE_CONFIG.projectId}) to enable Cloud Sync.`;
    if (statusEl) statusEl.textContent = domainMsg;
    showDynamicIsland("⚠️ Cloud Sync", domainMsg);
    return;
  }
  if (finalCode === "auth/operation-not-supported-in-this-environment") {
    const envMsg = isAr
      ? "المتصفح أو وضع التشغيل الحالي لا يدعم نافذة تسجيل دخول Google؛ افتح الرابط في Chrome أو Safari عبر HTTPS."
      : "This browser/context blocks Google OAuth popups; open via HTTPS in Chrome or Safari.";
    if (statusEl) statusEl.textContent = envMsg;
    showDynamicIsland("⚠️ Cloud Sync", envMsg);
    return;
  }
  const fallbackMsg = redactApiKey(lastErr?.message || "Google sign-in failed");
  if (statusEl) statusEl.textContent = fallbackMsg;
  showDynamicIsland("⚠️ Cloud Sync", fallbackMsg);
}

async function signOutWeb() {
  if (state.firebaseHandles?.authMod) {
    const { authMod, primaryAuth, webAuth, auth } = state.firebaseHandles;
    await Promise.allSettled([
      auth ? authMod.signOut(auth) : Promise.resolve(),
      primaryAuth ? authMod.signOut(primaryAuth) : Promise.resolve(),
      webAuth ? authMod.signOut(webAuth) : Promise.resolve()
    ]);
  }
  state.firebaseUser = null;
  renderAuthStatus();
  renderWebWidgetsHub();
}

function safeRuleTimestamp(fsMod, rawMs) {
  const safeMs = Math.min(Number(rawMs || Date.now()), Date.now() - 500);
  return fsMod.Timestamp.fromMillis(Math.max(1000, safeMs));
}

function readRuleTimestampMs(val, fallbackMs = Date.now()) {
  if (val && typeof val.toMillis === "function") return val.toMillis();
  if (typeof val === "number" && Number.isFinite(val)) return val;
  return fallbackMs;
}

function toValidFirestoreId(rawId, fallbackPrefix = "id") {
  const cleaned = String(rawId || "").replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
  return cleaned || uid(fallbackPrefix);
}

async function upsertUserProfileToFirebase(user) {
  if (!user || !state.firebaseHandles?.db || !state.firebaseHandles?.fsMod) return;
  try {
    const { db, fsMod } = state.firebaseHandles;
    const userRef = fsMod.doc(db, "users", user.uid);
    const nowTs = safeRuleTimestamp(fsMod, Date.now());
    const displayName = String(user.displayName || user.email || "Ask Ramses User").slice(0, 100);
    const snap = await fsMod.getDoc(userRef);
    const payload = {
      uid: user.uid,
      displayName,
      lastActiveAt: nowTs
    };
    if (user.email) payload.email = String(user.email).slice(0, 254);
    if (user.photoURL) payload.photoUrl = String(user.photoURL).slice(0, 1024);
    if (snap.exists()) {
      const existingData = snap.data() || {};
      if (existingData.createdAt) payload.createdAt = existingData.createdAt;
      await fsMod.setDoc(userRef, payload, { merge: true });
    } else {
      payload.createdAt = nowTs;
      await fsMod.setDoc(userRef, payload);
    }
  } catch (err) {
    console.warn("Firestore profile upsert warning:", err);
  }
}

async function persistSessionSnapshotToFirebase(sid) {
  if (!state.firebaseUser || !state.firebaseHandles) return;
  try {
    const { db, fsMod } = state.firebaseHandles;
    const uid = state.firebaseUser.uid;
    const sess = state.sessions.find((s) => s.id === sid);
    if (!sess) return;
    const safeSid = toValidFirestoreId(sid, "sess");
    const sessRef = fsMod.doc(db, "users", uid, "sessions", safeSid);
    const existingSessSnap = await fsMod.getDoc(sessRef);
    const safeTitle = String(sess.title || "Ask Ramses Chat").trim().slice(0, 200) || "Ask Ramses Chat";
    const updatedTs = safeRuleTimestamp(fsMod, sess.updatedAt || Date.now());

    if (existingSessSnap.exists()) {
      await fsMod.updateDoc(sessRef, {
        title: safeTitle,
        updatedAt: updatedTs,
        isPinned: Boolean(sess.isPinned)
      });
    } else {
      await fsMod.setDoc(sessRef, {
        id: safeSid,
        userId: uid,
        title: safeTitle,
        isPinned: Boolean(sess.isPinned),
        createdAt: safeRuleTimestamp(fsMod, sess.createdAt || Date.now()),
        updatedAt: updatedTs
      });
    }

    const msgs = state.messagesBySession[sid] || [];
    for (const m of msgs.slice(-6)) {
      const safeMid = toValidFirestoreId(m.id, "msg");
      const msgRef = fsMod.doc(db, "users", uid, "sessions", safeSid, "messages", safeMid);
      const msgText = String(m.text || "").slice(0, 20000);
      const msgTs = safeRuleTimestamp(fsMod, m.timestamp || Date.now());
      await fsMod.setDoc(msgRef, {
        id: safeMid,
        sessionId: safeSid,
        userId: uid,
        sender: m.sender === "USER" ? "USER" : "RAMSES",
        text: msgText,
        timestamp: msgTs,
        isVoiceResponse: Boolean(m.isVoiceResponse),
        isError: Boolean(m.isError)
      }, { merge: true });
    }
  } catch (err) {
    console.warn("Firestore session sync warning:", err);
  }
}

async function pullFirestoreSessions(uid) {
  if (!state.firebaseHandles) return;
  try {
    const { db, fsMod } = state.firebaseHandles;
    const snap = await fsMod.getDocs(fsMod.collection(db, "users", uid, "sessions"));
    let mergedCount = 0;
    for (const d of snap.docs) {
      if (!state.sessions.some((s) => s.id === d.id)) {
        const data = d.data();
        state.sessions.push({
          id: d.id,
          title: data.title || "Cloud Chat",
          createdAt: readRuleTimestampMs(data.createdAt, Date.now()),
          updatedAt: readRuleTimestampMs(data.updatedAt, Date.now()),
          isPinned: Boolean(data.isPinned)
        });
        const msgsSnap = await fsMod.getDocs(fsMod.collection(db, "users", uid, "sessions", d.id, "messages"));
        state.messagesBySession[d.id] = msgsSnap.docs.map((m) => {
          const md = m.data();
          return {
            id: m.id,
            sender: md.sender === "USER" ? "USER" : "AI",
            text: md.text || "",
            timestamp: readRuleTimestampMs(md.timestamp, 0),
            persona: md.sender === "USER" ? undefined : "RAMSES",
            isError: Boolean(md.isError)
          };
        }).sort((a, b) => a.timestamp - b.timestamp);
        mergedCount++;
      }
    }
    if (mergedCount > 0) {
      saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
      saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
      renderRecentList();
      renderMessages();
    }
  } catch (err) {
    console.warn("Firestore pull warning:", err);
  }
}

// =========================================================================
// Rendering & Interactive UI Bindings
// =========================================================================
function syncModelViewerStageHost() {
  const mv = document.getElementById("ramsesModelViewer");
  const geminiWrap = document.getElementById("desktopGeminiOrb") || document.getElementById("geminiHeroWrap");
  if (!mv) return;

  const isRamses = state.gem === "RAMSES";
  mv.classList.toggle("hidden", !isRamses);
  mv.toggleAttribute("hidden", !isRamses);
  if (geminiWrap) {
    geminiWrap.classList.toggle("hidden", isRamses);
    geminiWrap.setAttribute("aria-hidden", String(isRamses));
  }

  if (!isRamses) {
    if (typeof mv.pause === "function") {
      try { mv.pause(); } catch {}
    }
    ensureModelViewerShadowAlignment(mv);
    return;
  }

  enforceLockedNoZoomNoAutoRotate(mv, false);
  ensureModelViewerShadowAlignment(mv);
  attachModelViewerResizeObserver(mv);
  if (!mv.getAttribute("src") && !__cachedGlbPromise) {
    setupModelViewerStage();
  } else {
    syncModelViewerViewport(mv, !mv.dataset.initialFramed);
    resumeModelViewerAnimation(mv, false);
  }
}

function applyThemeAndLanguage() {
  const isAr = state.lang === "ar";
  document.documentElement.lang = isAr ? "ar" : "en";
  document.documentElement.dir = isAr ? "rtl" : "ltr";

  document.body.classList.toggle("theme-light", state.theme === "light");
  document.body.classList.toggle("theme-dark", state.theme !== "light");
  document.body.classList.toggle("gem-gemini", state.gem !== "RAMSES");
  document.body.classList.toggle("gem-ramses", state.gem === "RAMSES");

  const dict = I18N[state.lang] || I18N.ar;
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    if (dict[key]) el.textContent = dict[key];
  });

  const chatInp = document.getElementById("chatInput");
  if (chatInp) chatInp.placeholder = dict.inputPlaceholder;
  const desktopInp = document.getElementById("desktopMessageInput");
  if (desktopInp) desktopInp.placeholder = dict.inputPlaceholder;

  document.getElementById("gemRamsesBtn")?.classList.toggle("active", state.gem === "RAMSES");
  document.getElementById("gemGeminiBtn")?.classList.toggle("active", state.gem !== "RAMSES");
  document.getElementById("voiceMaleBtn")?.classList.toggle("active", state.voiceGender !== "FEMALE");
  document.getElementById("voiceFemaleBtn")?.classList.toggle("active", state.voiceGender === "FEMALE");

  const setChecked = (id, val) => {
    const el = document.getElementById(id);
    if (el) el.checked = Boolean(val);
  };
  setChecked("themeToggleInput", state.theme === "light");
  setChecked("webSearchToggle", state.webSearch);
  setChecked("autoSpeakToggle", state.autoSpeak);
  setChecked("notifToggleInput", state.notifEnabled);
  setChecked("dailyWisdomToggleInput", state.dailyWisdom);
  setChecked("stage3DToggleInput", !document.body.classList.contains("hero-collapsed"));

  const railPersonaIcon = document.querySelector("#ccRailPersonaBtn .widget-icon")
    || document.querySelector('[data-rail-action="persona"]');
  if (railPersonaIcon) {
    railPersonaIcon.textContent = state.gem === "RAMSES" ? "👑" : "✦";
  }

  syncModelViewerStageHost();

  if (typeof window.__refreshDesktopDrawer === "function") {
    window.__refreshDesktopDrawer();
  }
}

function renderAll() {
  renderStarters();
  renderMessages();
  renderRecentList();
  renderComposerPills();
  renderAuthStatus();
  updateBooksCountLabel();
  const bmSub = document.getElementById("bookmarksCountSub");
  if (bmSub) {
    bmSub.textContent = state.lang === "ar"
      ? `${state.bookmarks.length} مقتبس محفوظ`
      : `${state.bookmarks.length} saved bookmarks`;
  }
  if (typeof window.__refreshDesktopDrawer === "function") {
    window.__refreshDesktopDrawer();
  }
}

function updateBooksCountLabel() {
  const total = state.bundledBooks.length + state.customBooks.length || 18;
  const subEl = document.getElementById("booksCountSub");
  if (subEl) {
    subEl.textContent = state.lang === "ar" ? `${total} كتاباً مفهرساً + رفع ملفات` : `${total} indexed books + uploads`;
  }
  if (typeof window.__refreshDesktopDrawer === "function") {
    window.__refreshDesktopDrawer();
  }
}

function renderStarters() {
  const prompts = STARTERS[state.lang] || STARTERS.en;
  const wrap = document.getElementById("starterChips");
  if (wrap) {
    wrap.innerHTML = "";
    for (const text of prompts) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "starter-chip";
      btn.innerHTML = `<span>✦</span><span>${escapeHtml(text)}</span>`;
      btn.addEventListener("click", () => sendMessage(text));
      wrap.appendChild(btn);
    }
  }
  const deskWrap = document.getElementById("desktopStarterChips");
  if (deskWrap) {
    deskWrap.innerHTML = "";
    for (const text of prompts.slice(0, 4)) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "starter-chip";
      btn.innerHTML = `<span>✦</span><span>${escapeHtml(text)}</span>`;
      btn.addEventListener("click", () => sendMessage(text));
      deskWrap.appendChild(btn);
    }
  }
}

function buildMessageRowElement(m) {
  const isAr = state.lang === "ar";
  const row = document.createElement("div");
  row.className = `msg-row ${m.sender === "USER" ? "user" : "ai"}`;
  row.setAttribute("data-msg-id", m.id);

  const bubble = document.createElement("div");
  bubble.className = "msg-bubble";

  const label = m.sender === "USER"
    ? (isAr ? "أنت" : "You")
    : (m.persona === "GEMINI_DEFAULT" ? "Gemini" : (isAr ? "الملك رمسيس" : "King Ramses"));

  let inner = `<div class="msg-meta-header"><span>${escapeHtml(label)}</span></div>`;
  if (m.imageDataUrl) {
    inner += `<img class="msg-img-preview" src="${m.imageDataUrl}" alt="Attachment" />`;
  }
  if (m.fetchedImageUrl && /^https?:\/\//i.test(m.fetchedImageUrl)) {
    const altTxt = escapeHtml(m.fetchedImageTitle || (isAr ? "صورة من الإنترنت" : "Web image"));
    const srcLabel = escapeHtml(m.fetchedImageSource || (isAr ? "الإنترنت" : "Web"));
    const pageHref = m.fetchedImagePageUrl && /^https?:\/\//i.test(m.fetchedImagePageUrl)
      ? `<a class="msg-fetched-img-btn" href="${escapeHtml(m.fetchedImagePageUrl)}" target="_blank" rel="noopener noreferrer">🌐 ${srcLabel}</a>`
      : `<span class="msg-fetched-img-src">🌐 ${srcLabel}</span>`;
    inner += `<div class="msg-fetched-img-card">
      <img class="msg-fetched-img" src="${escapeHtml(m.fetchedImageUrl)}" alt="${altTxt}" loading="lazy" referrerpolicy="no-referrer" />
      <div class="msg-fetched-img-bar">
        ${pageHref}
        <button class="msg-fetched-img-btn fetched-zoom-act" type="button">🔍 ${isAr ? "تكبير" : "Preview"}</button>
        <a class="msg-fetched-img-btn" href="${escapeHtml(m.fetchedImageUrl)}" target="_blank" rel="noopener noreferrer">↗️ ${isAr ? "فتح" : "Open"}</a>
      </div>
    </div>`;
  }
  inner += `<div class="msg-markdown-body">${renderMarkdownSafe(m.text)}</div>`;

  if (m.groundingSources && m.groundingSources.length > 0) {
    inner += `<div class="sources-box"><div class="sources-title">${isAr ? "المصادر والمراجع:" : "Sources & Citations:"}</div><div class="sources-chips">${renderSourcesChipsHtml(m.groundingSources)}</div></div>`;
  }

  if (m.sender !== "USER") {
    const isSpeakingThis = Boolean(activeSpeakingMessageId && activeSpeakingMessageId === m.id);
    inner += `<div class="msg-actions">
      <button class="msg-act-btn speak-act${isSpeakingThis ? " active" : ""}" data-msg-id="${escapeHtml(m.id)}" type="button">🔊 ${isAr ? "استماع" : "Speak"}</button>
      <button class="msg-act-btn stop-speak-act" type="button">⏸️ ${isAr ? "إيقاف" : "Pause"}</button>
      <button class="msg-act-btn copy-act" type="button">📋 ${isAr ? "نسخ" : "Copy"}</button>
      <button class="msg-act-btn bookmark-act" type="button">🔖 ${isAr ? "حفظ" : "Save"}</button>
    </div>`;
  }

  bubble.innerHTML = inner;
  const fetchedImgEl = bubble.querySelector(".msg-fetched-img");
  if (fetchedImgEl && m.fetchedImageUrl) {
    fetchedImgEl.addEventListener("click", () => {
      openWebImageLightbox(m.fetchedImageUrl, m.fetchedImageTitle, m.fetchedImagePageUrl, m.fetchedImageSource);
    });
    fetchedImgEl.addEventListener("error", () => {
      fetchedImgEl.closest(".msg-fetched-img-card")?.classList.add("hidden");
    });
  }
  bubble.querySelector(".fetched-zoom-act")?.addEventListener("click", () => {
    openWebImageLightbox(m.fetchedImageUrl, m.fetchedImageTitle, m.fetchedImagePageUrl, m.fetchedImageSource);
  });
  bubble.querySelector(".speak-act")?.addEventListener("click", () => {
    const isCurrentlySpeakingThis = Boolean(
      activeSpeakingMessageId === m.id &&
      (ttsCurrentItem || ttsQueue.length || window.speechSynthesis?.speaking || window.speechSynthesis?.pending)
    );
    if (isCurrentlySpeakingThis) {
      stopAllSpeech();
    } else {
      speakText(m.text, { fromGesture: true, messageId: m.id });
    }
  });
  bubble.querySelector(".stop-speak-act")?.addEventListener("click", () => {
    stopAllSpeech();
  });
  bubble.querySelector(".copy-act")?.addEventListener("click", () => {
    navigator.clipboard?.writeText(m.text || "");
    showDynamicIsland("📋", isAr ? "تم نسخ النص" : "Copied to clipboard");
  });
  bubble.querySelector(".bookmark-act")?.addEventListener("click", () => {
    if (!state.bookmarks.some((b) => b.messageId === m.id)) {
      state.bookmarks.unshift({ id: uid("bm"), messageId: m.id, text: m.text, timestamp: Date.now() });
      saveJson(STORAGE_KEYS.BOOKMARKS, state.bookmarks);
      renderAll();
      showDynamicIsland("🔖", isAr ? "حُفظت في المحفوظات الملكية" : "Saved to Royal Bookmarks");
    }
  });

  row.appendChild(bubble);
  return row;
}

function appendSingleMessageDom(m) {
  const msgs = state.messagesBySession[state.currentSessionId] || [];
  const starterView = document.getElementById("starterView");
  const banner = document.getElementById("historyTopBanner");
  const list = document.getElementById("messagesList");
  const dStarter = document.getElementById("desktopStarterView");
  const dBanner = document.getElementById("desktopHistoryTopBanner");
  const dList = document.getElementById("desktopMessagesList");
  const isAr = state.lang === "ar";
  const bannerLabel = isAr
    ? `محادثة مستأنفة من السجل (${msgs.length}) • عرض الأرشيف`
    : `Resumed from local history (${msgs.length}) • Open Archive`;

  if (starterView) starterView.classList.toggle("hidden", msgs.length > 0);
  if (banner) banner.classList.toggle("hidden", msgs.length === 0);
  if (dStarter) dStarter.classList.toggle("hidden", msgs.length > 0);
  if (dBanner) dBanner.classList.toggle("hidden", msgs.length === 0);
  document.getElementById("desktopWorkspace")?.classList.toggle("mobile-has-messages", msgs.length > 0);
  if (msgs.length > 0) {
    const hb = document.getElementById("historyBannerText");
    const dhb = document.getElementById("desktopHistoryBannerText");
    if (hb) hb.textContent = bannerLabel;
    if (dhb) dhb.textContent = bannerLabel;
  }

  if (list) list.appendChild(buildMessageRowElement(m));
  if (dList) dList.appendChild(buildMessageRowElement(m));

  const scroller = document.getElementById("chatScrollArea");
  if (autoFollowWebScroll && scroller) {
    scroller.scrollTop = scroller.scrollHeight;
  }
  const dScroller = document.getElementById("desktopChatScroll");
  if (autoFollowWebScroll && dScroller) {
    dScroller.scrollTop = dScroller.scrollHeight;
  }
  updateScrollToBottomVisibility();
}

function renderMessages() {
  const msgs = state.messagesBySession[state.currentSessionId] || [];
  const starterView = document.getElementById("starterView");
  const banner = document.getElementById("historyTopBanner");
  const list = document.getElementById("messagesList");
  const dStarter = document.getElementById("desktopStarterView");
  const dBanner = document.getElementById("desktopHistoryTopBanner");
  const dList = document.getElementById("desktopMessagesList");
  const isAr = state.lang === "ar";
  const bannerLabel = isAr
    ? `محادثة مستأنفة من السجل (${msgs.length}) • عرض الأرشيف`
    : `Resumed from local history (${msgs.length}) • Open Archive`;

  if (starterView) starterView.classList.toggle("hidden", msgs.length > 0);
  if (banner) banner.classList.toggle("hidden", msgs.length === 0);
  if (dStarter) dStarter.classList.toggle("hidden", msgs.length > 0);
  if (dBanner) dBanner.classList.toggle("hidden", msgs.length === 0);
  document.getElementById("desktopWorkspace")?.classList.toggle("mobile-has-messages", msgs.length > 0);
  if (msgs.length > 0) {
    const hb = document.getElementById("historyBannerText");
    const dhb = document.getElementById("desktopHistoryBannerText");
    if (hb) hb.textContent = bannerLabel;
    if (dhb) dhb.textContent = bannerLabel;
  }

  if (list) {
    list.innerHTML = "";
    const frag = typeof document.createDocumentFragment === "function" ? document.createDocumentFragment() : null;
    for (const m of msgs) {
      const row = buildMessageRowElement(m);
      if (frag) frag.appendChild(row);
      else list.appendChild(row);
    }
    if (frag) list.appendChild(frag);
  }

  if (dList) {
    dList.innerHTML = "";
    const dFrag = typeof document.createDocumentFragment === "function" ? document.createDocumentFragment() : null;
    for (const m of msgs) {
      const row = buildMessageRowElement(m);
      if (dFrag) dFrag.appendChild(row);
      else dList.appendChild(row);
    }
    if (dFrag) dList.appendChild(dFrag);
  }

  const scroller = document.getElementById("chatScrollArea");
  if (autoFollowWebScroll && scroller) {
    scroller.scrollTop = scroller.scrollHeight;
  }
  const dScroller = document.getElementById("desktopChatScroll");
  if (autoFollowWebScroll && dScroller) {
    dScroller.scrollTop = dScroller.scrollHeight;
  }
  updateScrollToBottomVisibility();
}

let autoFollowWebScroll = true;

function updateScrollToBottomVisibility() {
  const msgs = state.messagesBySession[state.currentSessionId] || [];
  const scroller = document.getElementById("chatScrollArea");
  const btn = document.getElementById("scrollToBottomBtn");
  if (scroller && btn) {
    const distFromBottom = (scroller.scrollHeight || 0) - (scroller.scrollTop || 0) - (scroller.clientHeight || 0);
    btn.classList.toggle("hidden", !(msgs.length > 0 && distFromBottom > 56));
  }
  const dScroller = document.getElementById("desktopChatScroll");
  const dBtn = document.getElementById("desktopScrollToBottomBtn");
  if (dScroller && dBtn) {
    const distFromBottom = (dScroller.scrollHeight || 0) - (dScroller.scrollTop || 0) - (dScroller.clientHeight || 0);
    dBtn.classList.toggle("hidden", !(msgs.length > 0 && distFromBottom > 56));
  }
}

function scrollChatToBottom(smooth = true) {
  autoFollowWebScroll = true;
  const scroller = document.getElementById("chatScrollArea");
  if (scroller) {
    if (typeof scroller.scrollTo === "function") {
      scroller.scrollTo({ top: scroller.scrollHeight, behavior: smooth ? "smooth" : "auto" });
    } else {
      scroller.scrollTop = scroller.scrollHeight;
    }
  }
  const dScroller = document.getElementById("desktopChatScroll");
  if (dScroller) {
    if (typeof dScroller.scrollTo === "function") {
      dScroller.scrollTo({ top: dScroller.scrollHeight, behavior: smooth ? "smooth" : "auto" });
    } else {
      dScroller.scrollTop = dScroller.scrollHeight;
    }
  }
  document.getElementById("scrollToBottomBtn")?.classList.add("hidden");
  document.getElementById("desktopScrollToBottomBtn")?.classList.add("hidden");
}

function renderRecentList() {
  const wrap = document.getElementById("drawerRecentList");
  if (wrap) {
    const sorted = [...state.sessions]
      .sort((a, b) => (Boolean(b.isPinned) - Boolean(a.isPinned)) || (b.updatedAt - a.updatedAt))
      .slice(0, 4);

    wrap.innerHTML = "";
    if (sorted.length === 0) {
      wrap.innerHTML = `<div class="helper-note">${state.lang === "ar" ? "لا توجد محادثات بعد" : "No chats yet"}</div>`;
    } else {
      for (const s of sorted) {
        const item = document.createElement("div");
        item.className = `recent-item ${s.id === state.currentSessionId ? "active" : ""}`;
        item.innerHTML = `<span class="recent-title">${s.isPinned ? "📌 " : ""}${escapeHtml(s.title)}</span>`;
        item.addEventListener("click", () => selectSession(s.id));
        wrap.appendChild(item);
      }
    }
  }
  if (typeof window.__refreshDesktopDrawer === "function") {
    window.__refreshDesktopDrawer();
  }
}

function renderComposerPills() {
  document.getElementById("deepResearchPill")?.classList.toggle("hidden", !state.deepResearchMode);
  const deskResearchBtn = document.getElementById("desktopDeepResearchBtn");
  if (deskResearchBtn) {
    deskResearchBtn.classList.toggle("active-mode", Boolean(state.deepResearchMode));
    deskResearchBtn.setAttribute("aria-pressed", String(Boolean(state.deepResearchMode)));
  }

  const imgPill = document.getElementById("attachedImagePill");
  imgPill?.classList.toggle("hidden", !state.attachedImageDataUrl);
  const deskImgBadge = document.getElementById("desktopAttachedBadge");
  deskImgBadge?.classList.toggle("hidden", !state.attachedImageDataUrl);

  if (state.attachedImageDataUrl) {
    const mobThumb = document.getElementById("attachedImageThumb");
    if (mobThumb) mobThumb.src = state.attachedImageDataUrl;
    const deskThumb = document.getElementById("desktopAttachedThumb");
    if (deskThumb) deskThumb.src = state.attachedImageDataUrl;
  }
}

const UNKNOWN_PROFILE_SILHOUETTE_SVG =
  `<svg class="profile-silhouette-svg" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">` +
  `<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2c-2.5 0-4.71-1.28-6-3.22.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08-1.29 1.94-3.5 3.22-6 3.22z"/>` +
  `</svg>`;

function buildProfileAvatarHtml(activeUser) {
  if (activeUser) {
    const photo = String(activeUser.photoURL || "").trim();
    const initial = escapeHtml((activeUser.displayName || activeUser.email || "G")[0].toUpperCase());
    if (photo && /^https?:\/\//i.test(photo)) {
      return `<img class="profile-avatar-img" src="${escapeHtml(photo)}" alt="${escapeHtml(activeUser.displayName || "Google Account")}" referrerpolicy="no-referrer" onerror="this.outerHTML='${initial}'" />`;
    }
    return `<span>${initial}</span>`;
  }
  return UNKNOWN_PROFILE_SILHOUETTE_SVG;
}

function renderAuthStatus() {
  const isAr = state.lang === "ar";
  const box = document.getElementById("webAuthStatusText");
  const signInBtn = document.getElementById("googleSignInWebBtn");
  const signOutBtn = document.getElementById("googleSignOutWebBtn");
  const badge = document.getElementById("profileBtnBadge");
  const deskBadge = document.getElementById("desktopProfileBadge");
  const keyInput = document.getElementById("apiKeyInput");
  const clearKeyBtn = document.getElementById("clearApiKeyBtn");

  const activeUser = state.firebaseUser;
  const hasKey = hasValidPersonalApiKey();

  if (keyInput && document.activeElement !== keyInput) {
    keyInput.value = hasKey ? state.geminiApiKey : "";
  }
  if (clearKeyBtn) {
    clearKeyBtn.classList.toggle("hidden", !hasKey);
  }

  const avatarMarkup = buildProfileAvatarHtml(activeUser);

  if (activeUser) {
    if (box) box.textContent = `${activeUser.displayName || "Google User"} (${activeUser.email || "Firestore Sync Active"})`;
    signInBtn?.classList.add("hidden");
    signOutBtn?.classList.remove("hidden");
  } else {
    if (box) box.textContent = I18N[state.lang].guestStatus;
    signInBtn?.classList.remove("hidden");
    signOutBtn?.classList.add("hidden");
  }

  if (badge) badge.innerHTML = avatarMarkup;
  if (deskBadge) deskBadge.innerHTML = avatarMarkup;

  const autoTitle = document.getElementById("autoAiTitle");
  if (autoTitle) {
    autoTitle.textContent = hasKey
      ? (isAr ? "✅ مفتاحك الشخصي نشط — 1.5M توكن يومياً على حسابك" : "✅ Personal AI Studio Key Active (1.5M/day)")
      : I18N[state.lang].autoAiActiveTitle;
  }
}

// =========================================================================
// Modals & Feature Dialogs
// =========================================================================
function openModal(modalId) {
  document.getElementById("modalOverlay").classList.remove("hidden");
  document.querySelectorAll(".frosted-modal").forEach((m) => m.classList.add("hidden"));
  const targetModal = document.getElementById(modalId);
  targetModal.classList.remove("hidden");
  const mainMv = document.getElementById("ramsesModelViewer");
  if (mainMv) {
    mainMv.classList.toggle("live-suspended", modalId === "geminiLiveModal");
    if (modalId === "geminiLiveModal" && typeof mainMv.pause === "function") {
      try { mainMv.pause(); } catch {}
    }
  }
  if (typeof history?.pushState === "function" && (!history.state || !history.state.ramsesModal)) {
    try { history.pushState({ ramsesModal: modalId }, ""); } catch {}
  }
}

function closeAllModals(fromPopState = false) {
  const overlay = document.getElementById("modalOverlay");
  const wasOpen = overlay && !overlay.classList.contains("hidden");
  overlay.classList.add("hidden");
  document.querySelectorAll(".frosted-modal").forEach((m) => m.classList.add("hidden"));
  const liveMv = document.getElementById("liveRamsesModelViewer");
  if (liveMv) {
    if (typeof liveMv.pause === "function") {
      try { liveMv.pause(); } catch {}
    }
    if (liveMv.hasAttribute("src")) {
      liveMv.removeAttribute("src");
      try { liveMv.src = ""; } catch {}
    }
    delete liveMv.dataset.initialFramed;
  }
  const mainMv = document.getElementById("ramsesModelViewer");
  if (mainMv && mainMv.classList.contains("live-suspended")) {
    mainMv.classList.remove("live-suspended");
    if (state.gem === "RAMSES") {
      enforceLockedNoZoomNoAutoRotate(mainMv, false);
      ensureModelViewerShadowAlignment(mainMv);
      if (mainMv.loaded) {
        requestAnimationFrame(() => {
          playRamsesAnimation(
            [mainMv.getAttribute("animation-name") || "Idle_Normal", "Idle"],
            { loop: true, targetIds: ["ramsesModelViewer"] }
          );
        });
      }
    }
  }
  if (!fromPopState && wasOpen && history?.state?.ramsesModal && typeof history.back === "function") {
    try { history.back(); } catch {}
  }
}

function openHistoryArchiveModal() {
  openModal("historyModal");
  renderHistoryArchive("");
}

function renderHistoryArchive(query) {
  const isAr = state.lang === "ar";
  const q = query.trim().toLowerCase();
  const list = document.getElementById("historyArchiveList");
  list.innerHTML = "";

  const sorted = [...state.sessions].sort((a, b) => (Boolean(b.isPinned) - Boolean(a.isPinned)) || (b.updatedAt - a.updatedAt));
  for (const s of sorted) {
    const msgs = state.messagesBySession[s.id] || [];
    const hit = msgs.find((m) => (m.text || "").toLowerCase().includes(q));
    if (q && !s.title.toLowerCase().includes(q) && !hit) continue;

    const card = document.createElement("div");
    card.className = "archive-card";
    card.innerHTML = `
      <div class="archive-card-top">
        <strong>${s.isPinned ? "📌 " : ""}${escapeHtml(s.title)} (${msgs.length})</strong>
        <div class="archive-actions">
          <button class="icon-mini-btn pin-btn" type="button" title="Pin">📌</button>
          <button class="icon-mini-btn del-btn" type="button" title="Delete">🗑️</button>
        </div>
      </div>
      <div class="helper-note">${escapeHtml((hit?.text || msgs[msgs.length - 1]?.text || "").slice(0, 120))}</div>
      <button class="glass-action-btn gold-tint open-btn" type="button">${isAr ? "استئناف المحادثة" : "Resume Conversation"}</button>
    `;
    card.querySelector(".pin-btn").addEventListener("click", () => {
      s.isPinned = !s.isPinned;
      saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
      renderHistoryArchive(query);
      renderRecentList();
    });
    card.querySelector(".del-btn").addEventListener("click", () => {
      state.sessions = state.sessions.filter((x) => x.id !== s.id);
      delete state.messagesBySession[s.id];
      saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
      saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
      if (state.currentSessionId === s.id) createNewSession(true);
      renderHistoryArchive(query);
      renderRecentList();
    });
    card.querySelector(".open-btn").addEventListener("click", () => selectSession(s.id));
    list.appendChild(card);
  }
}

function openKnowledgeHub() {
  openModal("knowledgeModal");
  const list = document.getElementById("ragBooksList");
  const all = [...state.customBooks, ...state.bundledBooks];
  list.innerHTML = "";
  for (const b of all) {
    const meta = b.book || {};
    const div = document.createElement("div");
    div.className = "book-card";
    div.innerHTML = `<strong>📖 ${escapeHtml(meta.title || "Book")}</strong><small class="helper-note">${escapeHtml(meta.author || "")} • ${(b.chunks || []).length} مقاطع مفهرسة</small>`;
    list.appendChild(div);
  }
}

function openQuizModal() {
  openModal("quizModal");
  state.quizState = { idx: 0, score: 0, answered: false };
  renderQuizStep();
}

function renderQuizStep() {
  const isAr = state.lang === "ar";
  const body = document.getElementById("quizBody");
  const qs = QUIZ_BANK;
  const st = state.quizState;

  if (st.idx >= qs.length) {
    body.innerHTML = `
      <div class="status-box" style="text-align:center">
        <h3>🏆 ${isAr ? "نتيجتك الملكية:" : "Your Royal Score:"} ${st.score} / ${qs.length}</h3>
        <button id="restartQuizBtn" class="glass-action-btn gold-tint" type="button">${isAr ? "إعادة المسابقة" : "Play Again"}</button>
      </div>`;
    body.querySelector("#restartQuizBtn").addEventListener("click", openQuizModal);
    return;
  }

  const q = qs[st.idx];
  const opts = isAr ? q.optsAr : q.optsEn;
  body.innerHTML = `
    <div class="helper-note">${isAr ? q.catAr : q.catEn} • ${st.idx + 1}/${qs.length}</div>
    <h4 style="margin:4px 0">${escapeHtml(isAr ? q.qAr : q.qEn)}</h4>
    <div class="modal-options-list" style="padding:0">${opts.map((o, i) =>
      `<button class="dense-option-card quiz-opt" data-idx="${i}" type="button">${escapeHtml(o)}</button>`
    ).join("")}</div>
    <div id="quizFeedback" class="helper-note"></div>`;

  body.querySelectorAll(".quiz-opt").forEach((btn) => {
    btn.addEventListener("click", () => {
      if (st.answered) return;
      st.answered = true;
      const chosen = Number(btn.getAttribute("data-idx"));
      if (chosen === q.correct) st.score++;
      btn.classList.add("selected");
      const fb = body.querySelector("#quizFeedback");
      fb.innerHTML = `<div>${chosen === q.correct ? "✅" : "❌"} ${escapeHtml(isAr ? q.expAr : q.expEn)}</div>
        <button id="nextQuizBtn" class="glass-action-btn gold-tint" style="margin-top:8px" type="button">${isAr ? "التالي" : "Next"}</button>`;
      fb.querySelector("#nextQuizBtn").addEventListener("click", () => {
        st.idx++;
        st.answered = false;
        renderQuizStep();
      });
    });
  });
}

function openBookmarksModal() {
  openModal("bookmarksModal");
  const wrap = document.getElementById("bookmarksList");
  const isAr = state.lang === "ar";
  wrap.innerHTML = "";
  if (state.bookmarks.length === 0) {
    wrap.innerHTML = `<div class="helper-note">${isAr ? "لا توجد محفوظات بعد." : "No saved bookmarks yet."}</div>`;
    return;
  }
  for (const bm of state.bookmarks) {
    const card = document.createElement("div");
    card.className = "archive-card";
    card.innerHTML = `<div>${escapeHtml(bm.text)}</div>
      <div class="archive-actions">
        <button class="glass-action-btn subtle del-bm" type="button">🗑️ ${isAr ? "حذف" : "Delete"}</button>
      </div>`;
    card.querySelector(".del-bm").addEventListener("click", () => {
      state.bookmarks = state.bookmarks.filter((x) => x.id !== bm.id);
      saveJson(STORAGE_KEYS.BOOKMARKS, state.bookmarks);
      openBookmarksModal();
      renderAll();
    });
    wrap.appendChild(card);
  }
}

function openDevStudioModal() {
  openModal("devStudioModal");
  const cfg = state.devConfig;
  document.getElementById("devBookWeightRange").value = cfg.deepResearchBookWeightPercent;
  document.getElementById("devBookWeightVal").textContent = `${cfg.deepResearchBookWeightPercent}%`;
  document.getElementById("devMaxChunksRange").value = cfg.deepResearchMaxChunks;
  document.getElementById("devMaxChunksVal").textContent = `${cfg.deepResearchMaxChunks}`;
  document.getElementById("devBlueIntensityRange").value = cfg.blueIntensity;
  document.getElementById("devBlueIntensityVal").textContent = `${cfg.blueIntensity}%`;
  document.getElementById("devCustomPromptInput").value = cfg.customDirective || "";
}

// =========================================================================
// 6-Card Interactive Web Widgets Hub (Synchronized Live State)
// =========================================================================
function formatWidgetClock(secs) {
  const m = String(Math.floor(secs / 60)).padStart(2, "0");
  const s = String(secs % 60).padStart(2, "0");
  return `${m}:${s}`;
}

function openWidgetsHubModal() {
  openModal("widgetsModal");
  renderWebWidgetsHub();
}

function renderWebWidgetsHub() {
  const modal = document.getElementById("widgetsModal");
  if (!modal) return;
  const isAr = state.lang === "ar";
  const ws = state.widgetState;
  const hasKey = hasValidPersonalApiKey();

  // Widget 1: Personal Google AI Studio Key Quota (1.5M/day)
  const oauthBadge = document.getElementById("wOauthBadge");
  const oauthDesc = document.getElementById("wOauthDesc");
  const oauthBtn = document.getElementById("wOauthConnectBtn");
  if (oauthBadge) {
    oauthBadge.textContent = hasKey ? (isAr ? "1.5M نشط" : "1.5M Active") : (isAr ? "مطلوب مفتاح" : "Key Needed");
    oauthBadge.className = `perm-badge ${hasKey ? "granted" : ""}`;
  }
  if (oauthDesc) {
    oauthDesc.textContent = hasKey
      ? (isAr
          ? "✅ مفتاح Google AI Studio الشخصي مفعّل — 1.5 مليون توكن يومياً على حسابك فقط."
          : "✅ Personal Google AI Studio key active — 1.5M daily free tokens on your account.")
      : (isAr
          ? "🔑 أنشئ مفتاحك المجاني من Google AI Studio والصقه بنقرة واحدة لتحصل على 1.5M توكن يومياً على حسابك فقط."
          : "🔑 Create a free Google AI Studio key & paste in 1 tap for 1.5M daily tokens on your own account.");
  }
  if (oauthBtn) {
    oauthBtn.textContent = hasKey
      ? (isAr ? "✅ إدارة المفتاح" : "✅ Manage Key")
      : (isAr ? "🔑 إضافة / لصق المفتاح" : "🔑 Add / Paste Key");
  }

  // Widget 2: Live Pharaonic Quiz
  const q = QUIZ_BANK[ws.quizIdx % QUIZ_BANK.length];
  const opts = isAr ? q.optsAr : q.optsEn;
  const scoreEl = document.getElementById("wQuizScore");
  const qEl = document.getElementById("wQuizQuestion");
  const optsWrap = document.getElementById("wQuizOptions");
  const fbEl = document.getElementById("wQuizFeedback");
  if (scoreEl) scoreEl.textContent = `🏆 ${ws.quizScore}`;
  if (qEl) qEl.textContent = isAr ? q.qAr : q.qEn;
  if (fbEl) {
    fbEl.textContent = ws.quizAnswered
      ? (ws.quizSelected === q.correct ? `✅ ${isAr ? "صحيح!" : "Correct!"} ` : "❌ ") + (isAr ? q.expAr : q.expEn)
      : (isAr ? "اختر الإجابة الصحيحة" : "Pick an answer");
  }
  if (optsWrap) {
    optsWrap.innerHTML = "";
    opts.forEach((optText, i) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "widget-quiz-opt";
      if (ws.quizAnswered) {
        if (i === q.correct) b.classList.add("correct");
        else if (i === ws.quizSelected) b.classList.add("wrong");
      }
      b.textContent = optText;
      b.addEventListener("click", () => {
        if (ws.quizAnswered) return;
        ws.quizAnswered = true;
        ws.quizSelected = i;
        if (i === q.correct) ws.quizScore += 10;
        renderWebWidgetsHub();
      });
      optsWrap.appendChild(b);
    });
  }

  // Widget 3: Quick-Ask & Voice Carousel
  const prompts = STARTERS[state.lang] || STARTERS.en;
  const pEl = document.getElementById("wPromptText");
  if (pEl) pEl.textContent = prompts[((ws.promptIdx % prompts.length) + prompts.length) % prompts.length];

  // Widget 4: Royal Wisdom + TTS
  const wisdomPool = isAr ? WISDOMS_AR : WISDOMS_EN;
  const wEl = document.getElementById("wWisdomText");
  if (wEl) wEl.textContent = wisdomPool[((ws.wisdomIdx % wisdomPool.length) + wisdomPool.length) % wisdomPool.length];

  // Widget 5: Smart AI Control Deck
  const modelTag = document.getElementById("wDeckModelTag");
  const personaBtn = document.getElementById("wPersonaToggleBtn");
  const modelBtn = document.getElementById("wModelCycleBtn");
  const searchBtn = document.getElementById("wSearchToggleBtn");
  if (modelTag) modelTag.textContent = state.model;
  if (personaBtn) {
    personaBtn.textContent = state.gem === "RAMSES"
      ? (isAr ? "👑 الشخصية: اسأل رمسيس (اضغط للتبديل)" : "👑 Persona: Ask Ramses (Tap to switch)")
      : (isAr ? "✦ الشخصية: Gemini Blue (اضغط للتبديل)" : "✦ Persona: Gemini Blue (Tap to switch)");
  }
  if (modelBtn) {
    modelBtn.textContent = isAr ? `🧠 المحرك: ${state.model} (تبديل)` : `🧠 Model: ${state.model} (Cycle)`;
  }
  if (searchBtn) {
    searchBtn.textContent = state.webSearch
      ? (isAr ? "📚 دمج معرفة الكتب: مفعّل" : "📚 Book RAG Grounding: ON")
      : (isAr ? "📚 دمج معرفة الكتب: متوقف" : "📚 Book RAG Grounding: OFF");
  }

  // Widget 6: Focus Timer
  const timerEl = document.getElementById("wTimerDisplay");
  const startBtn = document.getElementById("wTimerStartBtn");
  const modeBtn = document.getElementById("wTimerModeBtn");
  if (timerEl) timerEl.textContent = formatWidgetClock(ws.timerSecs);
  if (startBtn) startBtn.textContent = ws.timerRunning ? "⏸" : "▶";
  if (modeBtn) modeBtn.textContent = ws.timerIsFocus ? (isAr ? "تركيز 25د" : "Focus 25m") : (isAr ? "راحة 5د" : "Break 5m");
}

// =========================================================================
// Event Binding & Split-Sheet Dragging & Service Worker
// =========================================================================
function syncRailUIState(expanded) {
  const rail = document.getElementById("controlRail");
  const icon = document.getElementById("railExpandIcon");
  const expandBtn = document.getElementById("railExpandBtn");
  const mobileBtn = document.getElementById("openDrawerBtn");
  const backdrop = document.getElementById("drawerBackdrop");
  if (!rail) return;
  rail.classList.toggle("expanded", expanded);
  if (icon) icon.textContent = expanded ? "›" : "‹";
  if (expandBtn) expandBtn.setAttribute("aria-expanded", String(Boolean(expanded)));
  if (mobileBtn) mobileBtn.setAttribute("aria-expanded", String(Boolean(expanded)));
  if (backdrop) {
    const showBackdrop = expanded && window.innerWidth <= 1023;
    backdrop.classList.toggle("hidden", !showBackdrop);
  }
}

function toggleDrawerOrSidebar() {
  const rail = document.getElementById("controlRail");
  if (!rail) return;
  syncRailUIState(!rail.classList.contains("expanded"));
}

function openDrawer() {
  syncRailUIState(true);
}

function closeDrawer() {
  syncRailUIState(false);
}

function handleRailQuickAction(action) {
  const isAr = state.lang === "ar";
  switch (action) {
    case "newChat":
      createNewSession(true);
      break;
    case "history":
      openHistoryArchiveModal();
      break;
    case "persona":
      state.gem = state.gem === "RAMSES" ? "GEMINI_DEFAULT" : "RAMSES";
      safeSetStorage(STORAGE_KEYS.GEM, state.gem);
      applyThemeAndLanguage();
      showDynamicIsland(state.gem === "RAMSES" ? "👑" : "✦", state.gem === "RAMSES" ? (isAr ? "تم التحويل إلى اسأل رمسيس" : "Switched to Ask Ramses") : "Gemini Blue");
      break;
    case "knowledge":
      openKnowledgeHub();
      break;
    case "widgets":
      openWidgetsHubModal();
      break;
    case "quiz":
      openQuizModal();
      break;
    case "bookmarks":
      openBookmarksModal();
      break;
    case "devStudio":
      openDevStudioModal();
      break;
    case "theme":
      state.theme = state.theme === "light" ? "dark" : "light";
      safeSetStorage(STORAGE_KEYS.THEME, state.theme);
      applyThemeAndLanguage();
      break;
    case "language":
      state.lang = state.lang === "ar" ? "en" : "ar";
      safeSetStorage(STORAGE_KEYS.LANG, state.lang);
      applyThemeAndLanguage();
      renderAll();
      checkPermissionsStatus();
      break;
    case "toggle3d": {
      const collapsed = document.body.classList.toggle("hero-collapsed");
      const chk = document.getElementById("stage3DToggleInput");
      if (chk) chk.checked = !collapsed;
      break;
    }
    case "notifications":
      openDrawer();
      break;
    case "expand":
    default:
      toggleDrawerOrSidebar();
      break;
  }
}

function bindUI() {
  document.getElementById("openDrawerBtn")?.addEventListener("click", toggleDrawerOrSidebar);
  document.getElementById("railExpandBtn")?.addEventListener("click", (e) => {
    e.stopPropagation();
    toggleDrawerOrSidebar();
  });
  document.getElementById("controlRail")?.addEventListener("click", (e) => {
    const rail = document.getElementById("controlRail");
    if (!rail.classList.contains("expanded") && !e.target.closest("[data-rail-action]")) {
      openDrawer();
    }
  });
  document.querySelectorAll("[data-rail-action]").forEach((btn) => {
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      handleRailQuickAction(btn.getAttribute("data-rail-action"));
    });
  });

  document.getElementById("scrollToBottomBtn")?.addEventListener("click", () => scrollChatToBottom(true));
  document.getElementById("chatScrollArea")?.addEventListener("scroll", () => {
    const scroller = document.getElementById("chatScrollArea");
    if (!scroller) return;
    const distFromBottom = (scroller.scrollHeight || 0) - (scroller.scrollTop || 0) - (scroller.clientHeight || 0);
    autoFollowWebScroll = distFromBottom <= 56;
    updateScrollToBottomVisibility();
  });

  document.getElementById("closeDrawerBtn")?.addEventListener("click", closeDrawer);
  document.getElementById("drawerBackdrop")?.addEventListener("click", closeDrawer);
  document.getElementById("inAppBannerClose")?.addEventListener("click", () => document.getElementById("inAppBanner")?.classList.add("hidden"));

  document.getElementById("stageResetCamBtn")?.addEventListener("click", () => {
    const mv = document.getElementById("ramsesModelViewer");
    if (!mv) return;
    enforceLockedNoZoomNoAutoRotate(mv, false);
    mv.setAttribute("camera-orbit", "0deg 84deg 4.05m");
    mv.setAttribute("camera-target", "0m 0.925m 0m");
    mv.setAttribute("field-of-view", "24deg");
    if (typeof mv.resetTurntableRotation === "function") {
      mv.resetTurntableRotation();
    }
    if (typeof mv.jumpCameraToGoal === "function") {
      mv.jumpCameraToGoal();
    }
  });

  document.getElementById("drawerNewChatBtn")?.addEventListener("click", () => { createNewSession(true); closeDrawer(); });
  document.getElementById("drawerHistoryBtn")?.addEventListener("click", () => { closeDrawer(); openHistoryArchiveModal(); });
  document.getElementById("historyBannerBtn")?.addEventListener("click", openHistoryArchiveModal);
  document.getElementById("historySearchInput")?.addEventListener("input", (e) => renderHistoryArchive(e.target.value));

  document.getElementById("gemRamsesBtn")?.addEventListener("click", () => {
    state.gem = "RAMSES";
    safeSetStorage(STORAGE_KEYS.GEM, "RAMSES");
    applyThemeAndLanguage();
    closeDrawer();
  });
  document.getElementById("gemGeminiBtn")?.addEventListener("click", () => {
    state.gem = "GEMINI_DEFAULT";
    safeSetStorage(STORAGE_KEYS.GEM, "GEMINI_DEFAULT");
    applyThemeAndLanguage();
    closeDrawer();
  });

  document.getElementById("openKnowledgeBtn")?.addEventListener("click", () => { closeDrawer(); openKnowledgeHub(); });
  document.getElementById("openWidgetsBtn")?.addEventListener("click", () => { closeDrawer(); openWidgetsHubModal(); });
  document.getElementById("starterWidgetsBtn")?.addEventListener("click", openWidgetsHubModal);
  document.getElementById("starterGuestOauthBtn")?.addEventListener("click", () => openModal("accountApiModal"));
  document.getElementById("openQuizBtn")?.addEventListener("click", () => { closeDrawer(); openQuizModal(); });
  document.getElementById("openBookmarksBtn")?.addEventListener("click", () => { closeDrawer(); openBookmarksModal(); });
  document.getElementById("exportPdfBtn")?.addEventListener("click", () => { closeDrawer(); window.print(); });
  document.getElementById("openDevStudioBtn")?.addEventListener("click", () => { closeDrawer(); openDevStudioModal(); });

  // Interactive Widgets Hub Controls
  document.getElementById("wOauthConnectBtn")?.addEventListener("click", () => {
    openModal("accountApiModal");
  });
  document.getElementById("wOauthDeepBtn")?.addEventListener("click", () => {
    state.deepResearchMode = true;
    renderComposerPills();
    closeAllModals();
    (document.getElementById("desktopMessageInput") || document.getElementById("chatInput"))?.focus();
  });
  document.getElementById("wQuizNextBtn")?.addEventListener("click", () => {
    const ws = state.widgetState;
    ws.quizIdx = (ws.quizIdx + 1) % QUIZ_BANK.length;
    ws.quizAnswered = false;
    ws.quizSelected = -1;
    renderWebWidgetsHub();
  });
  document.getElementById("wPromptPrevBtn")?.addEventListener("click", () => {
    const len = (STARTERS[state.lang] || STARTERS.en).length;
    state.widgetState.promptIdx = (state.widgetState.promptIdx - 1 + len) % len;
    renderWebWidgetsHub();
  });
  document.getElementById("wPromptNextBtn")?.addEventListener("click", () => {
    const len = (STARTERS[state.lang] || STARTERS.en).length;
    state.widgetState.promptIdx = (state.widgetState.promptIdx + 1) % len;
    renderWebWidgetsHub();
  });
  document.getElementById("wPromptSendBtn")?.addEventListener("click", () => {
    const prompts = STARTERS[state.lang] || STARTERS.en;
    const text = prompts[state.widgetState.promptIdx % prompts.length];
    closeAllModals();
    sendMessage(text);
  });
  document.getElementById("wPromptMicBtn")?.addEventListener("click", () => {
    closeAllModals();
    toggleVoiceInput();
  });
  document.getElementById("wPromptLiveBtn")?.addEventListener("click", () => {
    openGeminiLiveFullscreen(true);
  });
  document.getElementById("wWisdomNextBtn")?.addEventListener("click", () => {
    const pool = state.lang === "ar" ? WISDOMS_AR : WISDOMS_EN;
    state.widgetState.wisdomIdx = (state.widgetState.wisdomIdx + 1) % pool.length;
    renderWebWidgetsHub();
  });
  document.getElementById("wWisdomSpeakBtn")?.addEventListener("click", () => {
    const pool = state.lang === "ar" ? WISDOMS_AR : WISDOMS_EN;
    speakText(pool[state.widgetState.wisdomIdx % pool.length]);
  });
  document.getElementById("wWisdomAskBtn")?.addEventListener("click", () => {
    const pool = state.lang === "ar" ? WISDOMS_AR : WISDOMS_EN;
    const wisdom = pool[state.widgetState.wisdomIdx % pool.length];
    const prompt = state.lang === "ar" ? `اشرح لي معنى هذه الحكمة: ${wisdom}` : `Explain this royal wisdom: ${wisdom}`;
    closeAllModals();
    sendMessage(prompt);
  });
  document.getElementById("wPersonaToggleBtn")?.addEventListener("click", () => {
    state.gem = state.gem === "RAMSES" ? "GEMINI_DEFAULT" : "RAMSES";
    safeSetStorage(STORAGE_KEYS.GEM, state.gem);
    applyThemeAndLanguage();
    renderWebWidgetsHub();
  });
  document.getElementById("wModelCycleBtn")?.addEventListener("click", () => {
    const models = ["gemini-4-hydrogen", "gemini-3.1-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash"];
    const nextIdx = (models.indexOf(state.model) + 1) % models.length;
    state.model = models[nextIdx];
    safeSetStorage(STORAGE_KEYS.MODEL, state.model);
    applyThemeAndLanguage();
    renderWebWidgetsHub();
  });
  document.getElementById("wSearchToggleBtn")?.addEventListener("click", () => {
    state.webSearch = !state.webSearch;
    safeSetStorage(STORAGE_KEYS.WEB_SEARCH, String(state.webSearch));
    applyThemeAndLanguage();
    renderWebWidgetsHub();
  });
  document.getElementById("wTimerStartBtn")?.addEventListener("click", () => {
    const ws = state.widgetState;
    if (ws.timerRunning) {
      ws.timerRunning = false;
      clearInterval(ws.timerHandle);
      ws.timerHandle = null;
    } else {
      ws.timerRunning = true;
      ws.timerHandle = setInterval(() => {
        if (ws.timerSecs > 0) {
          ws.timerSecs--;
          renderWebWidgetsHub();
        } else {
          ws.timerRunning = false;
          clearInterval(ws.timerHandle);
          ws.timerHandle = null;
          renderWebWidgetsHub();
          dispatchWebNotification(
            state.lang === "ar" ? "⏱️ انتهى وقت المؤقت" : "⏱️ Focus Timer Complete",
            state.lang === "ar" ? "أحسنت! انتهت الجلسة بنجاح." : "Session completed cleanly."
          );
        }
      }, 1000);
    }
    renderWebWidgetsHub();
  });
  document.getElementById("wTimerResetBtn")?.addEventListener("click", () => {
    const ws = state.widgetState;
    ws.timerRunning = false;
    clearInterval(ws.timerHandle);
    ws.timerHandle = null;
    ws.timerSecs = ws.timerIsFocus ? 25 * 60 : 5 * 60;
    renderWebWidgetsHub();
  });
  document.getElementById("wTimerModeBtn")?.addEventListener("click", () => {
    const ws = state.widgetState;
    ws.timerRunning = false;
    clearInterval(ws.timerHandle);
    ws.timerHandle = null;
    ws.timerIsFocus = !ws.timerIsFocus;
    ws.timerSecs = ws.timerIsFocus ? 25 * 60 : 5 * 60;
    renderWebWidgetsHub();
  });
  document.getElementById("wOpenRagBtn")?.addEventListener("click", openKnowledgeHub);
  document.getElementById("wOpenBookmarksBtn")?.addEventListener("click", openBookmarksModal);

  document.getElementById("stage3DToggleInput")?.addEventListener("change", (e) => {
    document.body.classList.toggle("hero-collapsed", !e.target.checked);
    if (e.target.checked) {
      setTimeout(() => syncModelViewerViewport(document.getElementById("ramsesModelViewer")), 60);
    }
  });
  document.getElementById("themeToggleInput")?.addEventListener("change", (e) => {
    state.theme = e.target.checked ? "light" : "dark";
    safeSetStorage(STORAGE_KEYS.THEME, state.theme);
    applyThemeAndLanguage();
  });
  document.getElementById("webSearchToggle")?.addEventListener("change", (e) => {
    state.webSearch = e.target.checked;
    safeSetStorage(STORAGE_KEYS.WEB_SEARCH, String(state.webSearch));
  });
  document.getElementById("autoSpeakToggle")?.addEventListener("change", (e) => {
    state.autoSpeak = e.target.checked;
    safeSetStorage(STORAGE_KEYS.AUTO_SPEAK, String(state.autoSpeak));
  });
  document.getElementById("voiceMaleBtn")?.addEventListener("click", () => {
    state.voiceGender = "MALE";
    safeSetStorage(STORAGE_KEYS.VOICE_GENDER, "MALE");
    applyThemeAndLanguage();
  });
  document.getElementById("voiceFemaleBtn")?.addEventListener("click", () => {
    state.voiceGender = "FEMALE";
    safeSetStorage(STORAGE_KEYS.VOICE_GENDER, "FEMALE");
    applyThemeAndLanguage();
  });
  document.getElementById("languageToggleBtn")?.addEventListener("click", () => {
    state.lang = state.lang === "ar" ? "en" : "ar";
    safeSetStorage(STORAGE_KEYS.LANG, state.lang);
    applyThemeAndLanguage();
    renderAll();
    checkPermissionsStatus();
  });

  document.getElementById("notifToggleInput")?.addEventListener("change", async (e) => {
    state.notifEnabled = e.target.checked;
    safeSetStorage(STORAGE_KEYS.NOTIF_ENABLED, String(state.notifEnabled));
    if (state.notifEnabled && "Notification" in window && Notification.permission !== "granted") {
      await Notification.requestPermission();
      checkPermissionsStatus();
    }
  });
  document.getElementById("dailyWisdomToggleInput")?.addEventListener("change", async (e) => {
    state.dailyWisdom = e.target.checked;
    safeSetStorage(STORAGE_KEYS.DAILY_WISDOM, String(state.dailyWisdom));
    if (state.dailyWisdom && "Notification" in window && Notification.permission !== "granted") {
      await Notification.requestPermission();
      checkPermissionsStatus();
    }
  });
  document.getElementById("testNotifBtn")?.addEventListener("click", async () => {
    if ("Notification" in window && Notification.permission !== "granted") {
      await Notification.requestPermission();
      checkPermissionsStatus();
    }
    const isAr = state.lang === "ar";
    dispatchWebNotification(
      isAr ? "🔔 إشعارات Ask Ramses مفعّلة" : "🔔 Ask Ramses Notifications Active",
      isAr ? "تعمل تنبيهات المتصفح والتنبيه الفوري بنجاح." : "Web notifications and instant alerts are working cleanly."
    );
  });
  document.getElementById("requestAllPermsBtn")?.addEventListener("click", requestAllWebPermissions);

  document.getElementById("clearAllHistoryBtn")?.addEventListener("click", () => {
    state.sessions = [];
    state.messagesBySession = {};
    createNewSession(true);
    closeDrawer();
  });

  // Header & Composer
  document.getElementById("modelSelectorBtn")?.addEventListener("click", () => {
    openModal("modelSelectorModal");
    document.querySelectorAll(".model-option").forEach((el) => {
      el.classList.toggle("selected", el.getAttribute("data-model") === state.model);
    });
  });
  document.querySelectorAll(".model-option").forEach((el) => {
    el.addEventListener("click", () => {
      state.model = el.getAttribute("data-model");
      safeSetStorage(STORAGE_KEYS.MODEL, state.model);
      applyThemeAndLanguage();
      closeAllModals();
    });
  });

  document.getElementById("profileAuthBtn")?.addEventListener("click", () => openModal("accountApiModal"));
  document.getElementById("saveApiKeyBtn")?.addEventListener("click", () => {
    savePersonalApiKey(document.getElementById("apiKeyInput")?.value || "");
  });
  document.getElementById("autoPasteApiKeyBtn")?.addEventListener("click", autoPastePersonalApiKeyFromClipboard);
  document.getElementById("clearApiKeyBtn")?.addEventListener("click", clearPersonalApiKey);
  document.getElementById("toggleApiKeyVisibilityBtn")?.addEventListener("click", () => {
    const inp = document.getElementById("apiKeyInput");
    if (inp) inp.type = inp.type === "password" ? "text" : "password";
  });
  document.getElementById("googleSignInWebBtn")?.addEventListener("click", signInWithGoogleWeb);
  document.getElementById("googleSignOutWebBtn")?.addEventListener("click", signOutWeb);

  document.getElementById("plusMenuBtn")?.addEventListener("click", () => openModal("plusMenuModal"));
  document.getElementById("plusDeepResearchOption")?.addEventListener("click", () => {
    state.deepResearchMode = true;
    renderComposerPills();
    closeAllModals();
  });
  document.getElementById("clearDeepResearchBtn")?.addEventListener("click", () => {
    state.deepResearchMode = false;
    renderComposerPills();
  });
  document.getElementById("plusAttachImageOption")?.addEventListener("click", () => {
    closeAllModals();
    document.getElementById("imageFileInput")?.click();
  });
  document.getElementById("plusUploadBookOption")?.addEventListener("click", () => {
    closeAllModals();
    document.getElementById("bookFileInput")?.click();
  });
  document.getElementById("uploadBookModalBtn")?.addEventListener("click", () => document.getElementById("bookFileInput")?.click());
  document.getElementById("clearAttachedImageBtn")?.addEventListener("click", () => {
    state.attachedImageDataUrl = null;
    renderComposerPills();
  });

  document.getElementById("imageFileInput")?.addEventListener("change", (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      state.attachedImageDataUrl = reader.result;
      state.attachedImageMime = file.type || "image/jpeg";
      renderComposerPills();
    };
    reader.readAsDataURL(file);
    e.target.value = "";
  });

  document.getElementById("bookFileInput")?.addEventListener("change", async (e) => {
    const files = Array.from(e.target.files || []);
    for (const f of files) {
      const text = await f.text().catch(() => "");
      const clean = text.replace(/[^\x20-\x7E\u0600-\u06FF\n\r\t]/g, " ").replace(/\s+/g, " ").trim();
      const chunks = [];
      for (let i = 0; i < clean.length; i += 900) {
        chunks.push({
          chunkId: uid("chunk"),
          bookId: `usr_${f.name}`,
          bookTitle: f.name,
          pageRange: `ص ${Math.floor(i / 900) + 1}`,
          title: f.name,
          content: clean.slice(i, i + 900),
          keywords: tokenizeQuery(f.name)
        });
      }
      state.customBooks.unshift(prepareBundleIndexes({
        isUserBook: true,
        book: { bookId: `usr_${f.name}`, title: f.name, author: "User Upload" },
        chunks
      }));
    }
    saveJson(STORAGE_KEYS.CUSTOM_BOOKS, state.customBooks);
    updateBooksCountLabel();
    showDynamicIsland("📚", state.lang === "ar" ? "تم استيعاب الملف في مكتبة البحث" : "Book ingested into local RAG library");
    e.target.value = "";
  });

  // Dev Studio
  const bindRange = (id, labelId, suffix = "") => {
    document.getElementById(id)?.addEventListener("input", (e) => {
      const lbl = document.getElementById(labelId);
      if (lbl) lbl.textContent = `${e.target.value}${suffix}`;
    });
  };
  bindRange("devBookWeightRange", "devBookWeightVal", "%");
  bindRange("devMaxChunksRange", "devMaxChunksVal", "");
  bindRange("devBlueIntensityRange", "devBlueIntensityVal", "%");

  document.getElementById("saveDevStudioBtn")?.addEventListener("click", () => {
    state.devConfig = {
      deepResearchBookWeightPercent: Number(document.getElementById("devBookWeightRange")?.value || 85),
      deepResearchMaxChunks: Number(document.getElementById("devMaxChunksRange")?.value || 24),
      blueIntensity: Number(document.getElementById("devBlueIntensityRange")?.value || 85),
      customDirective: document.getElementById("devCustomPromptInput")?.value || ""
    };
    saveJson(STORAGE_KEYS.DEV_CONFIG, state.devConfig);
    closeAllModals();
    showDynamicIsland("🛠️", state.lang === "ar" ? "تم تطبيق إعدادات التطوير الفوري" : "Dev Studio tunables applied");
  });
  document.getElementById("resetDevStudioBtn")?.addEventListener("click", () => {
    state.devConfig = { ...DEFAULT_DEV_CONFIG };
    saveJson(STORAGE_KEYS.DEV_CONFIG, state.devConfig);
    openDevStudioModal();
  });

  document.getElementById("micVoiceBtn")?.addEventListener("click", toggleVoiceInput);
  document.getElementById("chatForm")?.addEventListener("submit", (e) => {
    e.preventDefault();
    sendMessage(document.getElementById("chatInput")?.value || "");
  });
  const chatInputEl = document.getElementById("chatInput");
  if (chatInputEl) {
    chatInputEl.addEventListener("input", autoResizeChatInput);
    let enterHandledTs = 0;
    chatInputEl.addEventListener("keydown", (e) => {
      if ((e.key === "Enter" || e.keyCode === 13) && !e.shiftKey) {
        e.preventDefault();
        enterHandledTs = Date.now();
        sendMessage(chatInputEl.value);
      }
    });
    chatInputEl.addEventListener("beforeinput", (e) => {
      if (e.inputType === "insertLineBreak" && Date.now() - enterHandledTs > 80) {
        e.preventDefault();
        sendMessage(chatInputEl.value);
      }
    });
  }

  document.querySelectorAll(".modal-close-btn").forEach((b) => b.addEventListener("click", closeAllModals));
  document.getElementById("modalOverlay")?.addEventListener("click", (e) => {
    if (e.target.id === "modalOverlay") closeAllModals();
  });

  // =========================================================================
  // Fullscreen APK-Style Gemini Live Call (3D Ramses + In-Call Chat & Files)
  // =========================================================================
  let liveCallActive = false;
  let liveRec = null;
  let liveMediaRecorder = null;
  let liveMediaStream = null;
  let liveAudioChunks = [];
  let liveUseAudioCaptureFallback = false;
  let liveRecConsecutiveErrors = 0;
  let liveCallSeconds = 0;
  let liveTimerHandle = null;
  let isLiveMicMuted = false;
  let isLiveSpeakerMuted = false;
  let isLiveSpeaking = false;
  let isLiveSpeechPaused = false;
  let isLiveTurnBusy = false;
  let lastLiveSpokenReply = "";
  let livePausedResumeText = "";
  let liveSpokenFinishedChars = 0;
  let liveRecRestartTimer = null;
  let liveRequestAbort = null;
  let liveAttachment = null; // { kind: "image"|"file", name, mime, dataUrl?, textContent? }

  const formatCallTime = (secs) => {
    const m = String(Math.floor(secs / 60)).padStart(2, "0");
    const s = String(secs % 60).padStart(2, "0");
    return `${m}:${s}`;
  };

  const updateLiveBadgeLabel = (connMode = "idle") => {
    const isAr = state.lang === "ar";
    const pill = document.getElementById("liveTimerPill");
    const badge = document.getElementById("liveModeBadge");
    if (!badge || !pill) return;
    pill.classList.toggle("connected", connMode === "connected");
    pill.classList.toggle("connecting", connMode === "connecting");
    const t = formatCallTime(liveCallSeconds);
    if (connMode === "connecting") {
      badge.textContent = isAr ? `جاري الاتصال... • ${t}` : `Connecting... • ${t}`;
    } else if (connMode === "connected") {
      badge.textContent = isAr ? `بث حي • ${t}` : `Live • ${t}`;
    } else {
      badge.textContent = `Live • ${t}`;
    }
  };

  const syncLiveUiControls = () => {
    const isAr = state.lang === "ar";
    const isGemini = state.gem === "GEMINI_DEFAULT";

    document.getElementById("liveRamsesStage")?.classList.toggle("hidden", isGemini);
    document.getElementById("liveOrbVisual")?.classList.toggle("hidden", !isGemini);

    const genderBtn = document.getElementById("liveGenderToggleBtn");
    if (genderBtn) {
      const isFemale = state.voiceGender === "FEMALE";
      genderBtn.classList.toggle("female", isFemale);
      genderBtn.textContent = isAr ? (isFemale ? "👩 امرأة" : "👨 رجل") : (isFemale ? "👩 Female" : "👨 Male");
    }

    const langBtn = document.getElementById("liveLangToggleBtn");
    if (langBtn) {
      langBtn.textContent = isAr ? "🇪🇬 عربي" : "🇬🇧 EN";
    }

    const spkBtn = document.getElementById("liveSpeakerToggleBtn");
    if (spkBtn) {
      spkBtn.classList.toggle("muted", isLiveSpeakerMuted);
      spkBtn.textContent = isLiveSpeakerMuted ? "🔇" : "🔊";
    }

    const liveInputEl = document.getElementById("liveChatInput");
    if (liveInputEl) {
      liveInputEl.placeholder = isAr
        ? (isGemini ? "اكتب لـ Gemini أو أرفق ملفاً أثناء المكالمة..." : "اكتب لرمسيس أو أرفق ملفاً أثناء المكالمة...")
        : "Type or attach a file while talking...";
    }

    renderLiveQuickPrompts();
  };

  const renderLiveQuickPrompts = () => {
    const row = document.getElementById("liveQuickPromptsRow");
    if (!row) return;
    const isAr = state.lang === "ar";
    const isGemini = state.gem === "GEMINI_DEFAULT";
    const prompts = isGemini
      ? (isAr
          ? ["✨ أهلاً Gemini، كيف حالك؟", "💻 اشرح لي فكرة برمجية بسرعة", "☀️ لخّص أهم نصائح اليوم", "📄 سأرفق ملفاً لتحليله"]
          : ["✨ Hey Gemini, how are you?", "💻 Explain a coding concept", "☀️ Quick daily briefing", "📄 Analyze a file for me"])
      : (isAr
          ? ["👑 من أنت يا رمسيس؟", "🏛️ كيف بنيت معبد أبو سمبل؟", "⚔️ حدثني عن معركة قادش", "📜 احكِ لي عن الملكة نفرتاري"]
          : ["👑 Who are you, Pharaoh?", "🏛️ Tell me about Abu Simbel", "⚔️ The Battle of Kadesh", "📜 Tell me about Nefertari"]);
    row.innerHTML = "";
    for (const prompt of prompts) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "live-quick-chip";
      btn.textContent = prompt;
      btn.addEventListener("click", () => {
        submitLiveInCallPrompt(prompt);
      });
      row.appendChild(btn);
    }
  };

  const renderLiveAttachmentPill = () => {
    const pill = document.getElementById("liveAttachedPill");
    const thumb = document.getElementById("liveAttachedThumb");
    const label = document.getElementById("liveAttachedLabel");
    if (!pill || !label || !thumb) return;
    if (!liveAttachment) {
      pill.classList.add("hidden");
      thumb.classList.add("hidden");
      thumb.src = "";
      label.textContent = "";
      return;
    }
    pill.classList.remove("hidden");
    label.textContent = liveAttachment.name;
    if (liveAttachment.kind === "image" && liveAttachment.dataUrl) {
      thumb.src = liveAttachment.dataUrl;
      thumb.classList.remove("hidden");
    } else {
      thumb.classList.add("hidden");
      thumb.src = "";
    }
  };

  const setLiveOrbState = (mode) => {
    const orbRing = document.querySelector("#liveOrbVisual .gemini-orb-ring");
    if (orbRing) {
      orbRing.classList.toggle("listening", mode === "listening");
      orbRing.classList.toggle("speaking", mode === "speaking");
    }
    const stage3d = document.getElementById("liveRamsesStage");
    if (stage3d) {
      stage3d.classList.toggle("listening", mode === "listening");
      stage3d.classList.toggle("speaking", mode === "speaking");
    }
    const eq = document.getElementById("liveEqualizerBars");
    if (eq) {
      eq.classList.remove("idle", "listening", "speaking", "thinking");
      eq.classList.add(mode || "idle");
    }
    const card = document.getElementById("liveTranscriptCard");
    card?.classList.toggle("speaking", mode === "speaking");

    const micBtn = document.getElementById("liveMicToggleBtn");
    if (micBtn) {
      micBtn.classList.toggle("listening", mode === "listening" && !isLiveMicMuted);
      micBtn.classList.toggle("speaking", mode === "speaking");
      micBtn.classList.toggle("muted", isLiveMicMuted);
      micBtn.textContent = isLiveMicMuted ? "🔇" : "🎙️";
    }

    if (mode === "speaking") {
      playRamsesAnimation(["Explain_Teacher", "Explain_OpenHands", "Explain_Storytelling"], { loop: true, targetIds: ["liveRamsesModelViewer"] });
    } else if (mode === "listening") {
      playRamsesAnimation(["Listen_Attentive", "Listen_Nodding", "Listen_HeadTilt"], { loop: true, targetIds: ["liveRamsesModelViewer"] });
    } else if (mode === "thinking") {
      playRamsesAnimation(["Think_HandOnChin", "Think", "Think_LookUp"], { loop: true, targetIds: ["liveRamsesModelViewer"] });
    } else {
      playRamsesAnimation(["Idle_Normal", "Idle"], { loop: true, targetIds: ["liveRamsesModelViewer"] });
    }
  };

  const stopLiveAudioRecorderOnly = () => {
    if (liveMediaRecorder) {
      const mr = liveMediaRecorder;
      liveMediaRecorder = null;
      try {
        mr.onstop = null;
        mr.ondataavailable = null;
        if (mr.state !== "inactive") mr.stop();
      } catch {}
    }
    if (liveMediaStream) {
      try { liveMediaStream.getTracks().forEach((t) => t.stop()); } catch {}
      liveMediaStream = null;
    }
    liveAudioChunks = [];
  };

  const stopLiveRecOnly = () => {
    if (liveRecRestartTimer) {
      clearTimeout(liveRecRestartTimer);
      liveRecRestartTimer = null;
    }
    if (liveRec) {
      const r = liveRec;
      liveRec = null;
      try {
        r.onend = null;
        r.onerror = null;
        r.onresult = null;
        r.stop();
      } catch {}
    }
    stopLiveAudioRecorderOnly();
  };

  const scheduleLiveMicResume = (delayMs = 450) => {
    if (liveRecRestartTimer) clearTimeout(liveRecRestartTimer);
    if (!liveCallActive || isLiveMicMuted || isLiveTurnBusy || isLiveSpeaking || isLiveSpeechPaused) return;
    if (liveUseAudioCaptureFallback) return;
    liveRecRestartTimer = setTimeout(() => {
      liveRecRestartTimer = null;
      if (liveCallActive && !isLiveMicMuted && !isLiveTurnBusy && !isLiveSpeaking && !isLiveSpeechPaused) {
        startLiveSpeechFallback();
      }
    }, delayMs);
  };

  const interruptLivePlayback = (resumeMic = false, markPaused = false) => {
    if (markPaused) {
      const remaining = cleanSpeechText(lastLiveSpokenReply).slice(liveSpokenFinishedChars).trim();
      livePausedResumeText = remaining || cleanSpeechText(lastLiveSpokenReply);
    } else {
      livePausedResumeText = "";
    }
    isLiveSpeaking = false;
    isLiveSpeechPaused = Boolean(markPaused);
    stopAllSpeech();
    setLiveOrbState(liveCallActive ? (isLiveMicMuted || markPaused ? "idle" : "listening") : "idle");
    if (liveCallActive && !isLiveTurnBusy) {
      const isAr = state.lang === "ar";
      const statusEl = document.getElementById("liveStatusText");
      if (statusEl) {
        statusEl.textContent = markPaused
          ? (isAr ? "تم إيقاف الكلام مؤقتاً • اضغط 🎙️ للتحدث" : "Paused • Tap 🎙️ to talk")
          : (isLiveMicMuted
              ? (isAr ? "الميكروفون مكتوم • اضغط 🎙️ للتحدث" : "Mic muted • Tap 🎙️ to speak")
              : (isAr ? "🎙️ أستمع إليك الآن..." : "🎙️ Listening..."));
      }
      if (resumeMic && !markPaused && !isLiveMicMuted && !liveUseAudioCaptureFallback) {
        scheduleLiveMicResume(240);
      }
    }
  };

  const stopLiveCallTimer = () => {
    if (liveTimerHandle) {
      clearInterval(liveTimerHandle);
      liveTimerHandle = null;
    }
  };

  const startLiveCallTimer = () => {
    stopLiveCallTimer();
    liveCallSeconds = 0;
    updateLiveBadgeLabel(liveCallActive ? "connected" : "idle");
    liveTimerHandle = setInterval(() => {
      liveCallSeconds++;
      updateLiveBadgeLabel(liveCallActive ? "connected" : "idle");
    }, 1000);
  };

  const syncDesktopLiveHud = (active) => {
    const waveBtn = document.getElementById("desktopVoiceWaveBtn");
    const hud = document.getElementById("desktopVoiceCallHud");
    const hudLabel = document.getElementById("desktopHudLabel");
    if (waveBtn) {
      waveBtn.classList.toggle("voice-active", active);
      waveBtn.setAttribute("aria-pressed", String(active));
    }
    if (hud) {
      hud.classList.toggle("active", active);
    }
    if (hudLabel) {
      hudLabel.textContent = state.lang === "ar"
        ? `مكالمة صوتية حية • ${state.gem === "RAMSES" ? "اسأل رمسيس" : "Gemini Blue"}`
        : `Voice Call Active • ${state.gem === "RAMSES" ? "Ask Ramses" : "Gemini Blue"}`;
    }
  };

  const stopGeminiLiveSession = () => {
    liveCallActive = false;
    isLiveMicMuted = false;
    isLiveTurnBusy = false;
    isLiveSpeaking = false;
    if (liveRequestAbort) { try { liveRequestAbort.abort(); } catch {} liveRequestAbort = null; }
    stopLiveCallTimer();
    stopLiveRecOnly();
    interruptLivePlayback(false);
    updateLiveBadgeLabel("idle");
    setLiveOrbState("idle");
    syncDesktopLiveHud(false);
    if (typeof window.__refreshDesktopDrawer === "function") window.__refreshDesktopDrawer();
  };

  const normalizeArabicForLiveMatch = (raw) => String(raw || "")
    .toLowerCase()
    .replace(/[\u064B-\u065F\u0670]/g, "")
    .replace(/[أإآ]/g, "ا")
    .replace(/ى/g, "ي")
    .replace(/ة/g, "ه")
    .replace(/[؟?!.,،؛:()«»"']/g, " ")
    .replace(/\s+/g, " ")
    .trim();

  const buildInstantLiveOfflineReply = (promptText, bookHits, isAr) => {
    const qNorm = normalizeArabicForLiveMatch(promptText);
    const isGemini = state.gem === "GEMINI_DEFAULT";
    const isIdentity = /(^| )(من انت|اسمك|مين انت|عرف نفسك|who are you|your name|introduce)($| )/.test(qNorm);
    const isGreeting = /(^| )(السلام عليكم|اهلا|مرحبا|ازيك|ازيكم|عامل ايه|اخبارك|صباح الخير|مساء الخير|هلا|هاي|hello|hi|hey)($| )/.test(qNorm);

    if (isIdentity) {
      return isAr
        ? (isGemini
            ? "أنا مساعد Gemini الذكي، جاهز لمساعدتك بسرعة في الأسئلة والبرمجة والتحليل."
            : "أنا الملك رمسيس الثاني، فرعون مصر العظيم وباني معبدي أبو سمبل وصاحب أول معاهدة سلام في التاريخ. اسألني ما تشاء عن حضارتنا أو أي موضوع عصري.")
        : (isGemini
            ? "I am Gemini, ready to help you quickly with answers, coding, and analysis."
            : "I am King Ramses II, Pharaoh of Egypt's 19th Dynasty and builder of Abu Simbel. Ask me anything about Egypt's heritage or modern knowledge.");
    }
    if (isGreeting && bookHits.length === 0) {
      return isAr
        ? (isGemini
            ? "أهلاً بك! أنا بخير وبجاهزية تامة — صوتي ومحادثتك جاهزان، اسألني ما تريد."
            : "أهلاً بك في حضرتي الملكية! أنا بخير وأسمعك بوضوح — تفضل بسؤالك يا صديقي.")
        : "I'm doing great and I hear you clearly — ask me anything!";
    }
    if (bookHits.length > 0) {
      const topHits = bookHits.slice(0, 2);
      const summary = topHits.map((b) => {
        const snippet = cleanSpeechText(b.content).slice(0, 240);
        return `${snippet}`;
      }).join(" ");
      const sourceNote = isAr
        ? `وبحسب كتاب ${topHits[0].bookTitle} (${topHits[0].pageRange}): ${summary}`
        : `According to ${topHits[0].bookTitle} (${topHits[0].pageRange}): ${summary}`;
      return sourceNote;
    }
    return isAr
      ? "سمعت سؤالك بوضوح. ولإجابات ذكاء اصطناعي سحابية مباشرة غير محدودة، أضف مفتاح Google AI Studio المجاني من أيقونة الحساب أعلى الشاشة، أو اسألني الآن عن تاريخ مصر ورمسيس وأبو سمبل."
      : "I heard your question clearly. For full open-ended cloud AI answers, add your free Google AI Studio key from the profile button, or ask me about Egyptology and our 18-book archive right now.";
  };

  const submitLiveInCallPrompt = async (rawText, audioPayload = null) => {
    const isAr = state.lang === "ar";
    const att = liveAttachment;
    const text = (rawText || "").trim();
    if (!text && !att && !audioPayload) return;

    if (liveRequestAbort) { try { liveRequestAbort.abort(); } catch {} }
    liveRequestAbort = new AbortController();
    const myAbort = liveRequestAbort;

    liveAttachment = null;
    renderLiveAttachmentPill();
    const liveInput = document.getElementById("liveChatInput");
    if (liveInput) {
      liveInput.value = "";
      liveInput.style.height = "28px";
    }

    const displayEcho = audioPayload
      ? (isAr ? "🎙️ رسالة صوتية..." : "🎙️ Voice message...")
      : (att ? `${text || (isAr ? "حلّل هذا الملف" : "Analyze this file")} [${att.name}]` : text);
    const echoEl = document.getElementById("liveUserTranscript");
    if (echoEl) {
      echoEl.textContent = `« ${displayEcho} »`;
      echoEl.classList.remove("hidden");
    }

    stopLiveRecOnly();
    interruptLivePlayback(false, false);
    isLiveSpeechPaused = false;
    livePausedResumeText = "";
    liveSpokenFinishedChars = 0;
    isLiveTurnBusy = true;
    setLiveOrbState("thinking");
    const statusEl = document.getElementById("liveStatusText");
    if (statusEl) statusEl.textContent = isAr ? "⚡ جارٍ التحضير للرد..." : "⚡ Preparing response...";

    const effectivePrompt = audioPayload
      ? (isAr ? "استمع للرسالة الصوتية المرفقة وأجب مباشرة بأسلوب صوتي واضح وموجز (٢ إلى ٤ جمل)." : "Listen to the attached voice clip and answer clearly in 2-4 spoken sentences.")
      : (att?.textContent
          ? `${text || (isAr ? "حلّل هذا الملف بدقة واستخرج أهم النقاط:" : "Analyze this file carefully and summarize key points:")}\n\n[Attached File: ${att.name}]\n${att.textContent.slice(0, 12000)}`
          : (text || (isAr ? "حلّل هذه الصورة بالتفصيل." : "Analyze this image in detail.")));

    const sid = state.currentSessionId;
    const msgs = (state.messagesBySession[sid] ||= []);
    const historySnapshot = [...msgs];
    const now = Date.now();
    msgs.push({
      id: uid("msg"),
      sender: "USER",
      text: displayEcho,
      timestamp: now,
      imageDataUrl: att?.kind === "image" ? att.dataUrl : null
    });
    const aiMsgId = uid("msg");
    msgs.push({ id: aiMsgId, sender: "RAMSES", text: "", timestamp: now + 1, sources: [] });
    saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
    renderMessages();

    const isHistoricalQuery = Boolean(att) || /(رمسيس|فرعون|معبد|ابو سمبل|أبو سمبل|قادش|نفرتاري|مصر القديم|المتحف|أثر|آثار|اهرام|هرم|مومياء|هيروغليف|توت|سيتي|حتشبسوت|الكرنك|الاقصر|الأقصر|طيبة|منف|النوبة|كتاب|كتب|ramses|rameses|pharaoh|egypt|temple|abu simbel|kadesh|nefertari|museum|mummy|pyramid|sphinx|hieroglyph|dynasty)/i.test(effectivePrompt);
    const bookHits = (state.webSearch && !audioPayload && isHistoricalQuery) ? retrieveBookPassages(effectivePrompt, 3, 2) : [];
    const transcriptEl = document.getElementById("liveTranscriptText");
    let finalReply = "";

    // Progressive sentence-by-sentence speech queue while tokens stream in
    let spokenCharCursor = 0;
    let queuedSpeechSegments = 0;
    let finishedSpeechSegments = 0;
    let streamFinished = false;

    const handleLiveSpeechCompleteCheck = () => {
      if (!liveCallActive || myAbort.signal.aborted) return;
      if (streamFinished && finishedSpeechSegments >= queuedSpeechSegments) {
        isLiveSpeaking = false;
        isLiveTurnBusy = false;
        if (!isLiveSpeechPaused) livePausedResumeText = "";
        setLiveOrbState(isLiveMicMuted || isLiveSpeechPaused ? "idle" : "listening");
        if (statusEl && !isLiveSpeechPaused) {
          statusEl.textContent = isLiveMicMuted
            ? (isAr ? "الميكروفون مكتوم • اضغط 🎙️ للتحدث" : "Mic muted • Tap 🎙️ to speak")
            : (liveUseAudioCaptureFallback
                ? (isAr ? "🎙️ اضغط زر المايك للتحدث" : "🎙️ Tap Mic to speak")
                : (isAr ? "🎙️ دورك الآن — تحدّث أو اكتب" : "🎙️ Listening for your voice..."));
        }
        if (!isLiveMicMuted && !isLiveSpeechPaused) scheduleLiveMicResume(320);
      }
    };

    const enqueueLiveSpeechChunk = (segmentText, endOffset = 0) => {
      const cleanSeg = cleanSpeechText(segmentText);
      if (!cleanSeg || isLiveSpeakerMuted || isLiveSpeechPaused || !liveCallActive || myAbort.signal.aborted) return;
      const shouldResetFirst = queuedSpeechSegments === 0;
      queuedSpeechSegments++;
      isLiveSpeaking = true;
      setLiveOrbState("speaking");
      if (statusEl) statusEl.textContent = isAr ? "🔊 يتحدث الآن..." : "🔊 Speaking...";

      speakText(cleanSeg, {
        queue: !shouldResetFirst,
        onStart: () => {
          if (liveCallActive && !myAbort.signal.aborted && !isLiveSpeechPaused) {
            isLiveSpeaking = true;
            setLiveOrbState("speaking");
          }
        },
        onEnd: () => {
          if (endOffset > liveSpokenFinishedChars) {
            liveSpokenFinishedChars = endOffset;
          }
          finishedSpeechSegments++;
          handleLiveSpeechCompleteCheck();
        }
      });
    };

    const flushReadyStreamSpeech = (fullText, forceRemainder = false) => {
      if (isLiveSpeakerMuted || isLiveSpeechPaused || !liveCallActive || myAbort.signal.aborted) return;
      const unseen = fullText.slice(spokenCharCursor);
      if (!unseen) return;

      if (!forceRemainder) {
        const match = unseen.match(/([\s\S]{18,}?[.!?؟\n]+|[\s\S]{48,}?[،,]\s)/);
        if (match) {
          const piece = match[1];
          spokenCharCursor += piece.length;
          enqueueLiveSpeechChunk(piece, spokenCharCursor);
        }
      } else {
        const rest = unseen.trim();
        spokenCharCursor = fullText.length;
        if (rest) enqueueLiveSpeechChunk(rest, spokenCharCursor);
      }
    };

    try {
      const liveCard = document.getElementById("liveTranscriptCard");
      const existingLivePreview = document.getElementById("liveFetchedImagePreview");
      if (existingLivePreview) existingLivePreview.remove();

      if (!audioPayload && isWebImageRequest(effectivePrompt, att?.kind === "image")) {
        if (transcriptEl) {
          transcriptEl.textContent = isAr ? "🔍 جارٍ جلب الصورة من الإنترنت..." : "🔍 Fetching photo from the internet...";
        }
        const imgResult = await fetchInternetImage(effectivePrompt, bookHits, isAr);
        if (myAbort.signal.aborted || !liveCallActive) {
          isLiveTurnBusy = false;
          return;
        }
        if (imgResult.isSuccess && imgResult.imageUrl) {
          updateMessageFetchedImage(sid, aiMsgId, imgResult);
          if (liveCard) {
            const previewImg = document.createElement("img");
            previewImg.id = "liveFetchedImagePreview";
            previewImg.className = "live-fetched-img";
            previewImg.src = imgResult.imageUrl;
            previewImg.alt = imgResult.title || "";
            previewImg.referrerPolicy = "no-referrer";
            previewImg.addEventListener("click", () => {
              openWebImageLightbox(imgResult.imageUrl, imgResult.title, imgResult.pageUrl, imgResult.sourceName);
            });
            liveCard.insertBefore(previewImg, transcriptEl || null);
          }
          finalReply = isAr
            ? `أحضرت لك صورة ${imgResult.title} من الإنترنت (${imgResult.sourceName}) وعرضتها لك على الشاشة وفي المحادثة.`
            : `I fetched an image of ${imgResult.title} from ${imgResult.sourceName} and displayed it on screen.`;
        } else {
          finalReply = imgResult.captionText;
        }
        lastLiveSpokenReply = finalReply;
        if (transcriptEl) transcriptEl.textContent = finalReply;
        updateMessageText(sid, aiMsgId, imgResult.captionText || finalReply, true);
        updateMessageSources(sid, aiMsgId, imgResult.sources || []);
      } else if (hasValidPersonalApiKey()) {
        finalReply = await streamGeminiResponse({
          prompt: effectivePrompt,
          history: historySnapshot,
          bookHits,
          isDeepResearch: false,
          attachedImg: att?.kind === "image" ? att.dataUrl : null,
          attachedMime: att?.mime || "image/jpeg",
          attachedAudio: audioPayload?.data || null,
          attachedAudioMime: audioPayload?.mime || "audio/webm",
          isLiveVoice: true,
          signal: myAbort.signal,
          onChunk: (partial) => {
            lastLiveSpokenReply = partial;
            if (transcriptEl) transcriptEl.textContent = partial;
            updateMessageText(sid, aiMsgId, partial, false);
            flushReadyStreamSpeech(partial, false);
          }
        });
      } else {
        finalReply = att?.textContent
          ? (isAr
              ? `تم استلام الملف ${att.name}. أضف مفتاح Google AI Studio الشخصي لتحليل الملفات بحصة مليون ونصف توكن يومياً.`
              : `Received ${att.name}. Add your personal Google AI Studio key for full file analysis.`)
          : buildInstantLiveOfflineReply(effectivePrompt, bookHits, isAr);
      }

      if (myAbort.signal.aborted || !liveCallActive) {
        isLiveTurnBusy = false;
        return;
      }

      if (!finalReply) finalReply = "";
      lastLiveSpokenReply = finalReply;
      if (transcriptEl) transcriptEl.textContent = finalReply;
      if (!(!audioPayload && isWebImageRequest(effectivePrompt, att?.kind === "image"))) {
        updateMessageText(sid, aiMsgId, finalReply, true);
        updateMessageSources(sid, aiMsgId, bookHits.slice(0, 3));
      }

      streamFinished = true;
      flushReadyStreamSpeech(finalReply, true);

      if (isLiveSpeakerMuted || isLiveSpeechPaused || queuedSpeechSegments === 0) {
        isLiveSpeaking = false;
        isLiveTurnBusy = false;
        setLiveOrbState(isLiveMicMuted || isLiveSpeechPaused ? "idle" : "listening");
        if (statusEl && !isLiveSpeechPaused) {
          statusEl.textContent = isLiveMicMuted
            ? (isAr ? "الميكروفون مكتوم • اضغط 🎙️ للتحدث" : "Mic muted • Tap 🎙️ to speak")
            : (isAr ? "🎙️ دورك الآن — تحدّث أو اكتب" : "🎙️ Listening...");
        }
        if (!isLiveMicMuted && !isLiveSpeechPaused) scheduleLiveMicResume(320);
      } else {
        handleLiveSpeechCompleteCheck();
      }
    } catch (err) {
      if (myAbort.signal.aborted) {
        isLiveTurnBusy = false;
        isLiveSpeaking = false;
        return;
      }
      isLiveTurnBusy = false;
      isLiveSpeaking = false;
      const errDetail = err?.name === "AbortError"
        ? (isAr ? "انتهت مهلة الاتصال بالخادم، حاول مجدداً." : "Connection timed out, please try again.")
        : redactApiKey(err?.message || "Network error");
      const errMsg = isAr ? `تعذر الرد: ${errDetail}` : `Reply failed: ${errDetail}`;
      lastLiveSpokenReply = errMsg;
      if (transcriptEl) transcriptEl.textContent = errMsg;
      updateMessageText(sid, aiMsgId, errMsg, true, true);
      setLiveOrbState(liveCallActive && !isLiveMicMuted ? "listening" : "idle");
      if (statusEl) statusEl.textContent = isAr ? "تعذر الرد — يمكنك المحاولة مجدداً" : "Failed — try again";
      if (!isLiveSpeakerMuted && !isLiveSpeechPaused && liveCallActive) {
        speakText(errMsg.slice(0, 220), { onEnd: () => scheduleLiveMicResume(380) });
      } else {
        scheduleLiveMicResume(500);
      }
    }
  };

  const startLiveAudioCaptureFallback = async () => {
    const isAr = state.lang === "ar";
    const statusEl = document.getElementById("liveStatusText");
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || typeof MediaRecorder === "undefined") {
      if (statusEl) {
        statusEl.textContent = isAr
          ? "💬 المتصفح يمنع المايك هنا — اكتب رسالتك أو اختر سؤالاً سريعاً وسيرد رمسيس بالصوت"
          : "💬 Browser blocks mic here — type or tap a quick chip and Ramses will reply aloud";
      }
      setLiveOrbState("idle");
      return;
    }

    if (liveMediaRecorder && liveMediaRecorder.state === "recording") {
      liveMediaRecorder.stop();
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      liveMediaStream = stream;
      const mimeType = MediaRecorder.isTypeSupported("audio/webm")
        ? "audio/webm"
        : (MediaRecorder.isTypeSupported("audio/mp4") ? "audio/mp4" : "");
      const recorder = mimeType ? new MediaRecorder(stream, { mimeType }) : new MediaRecorder(stream);
      liveAudioChunks = [];
      recorder.ondataavailable = (ev) => {
        if (ev.data && ev.data.size > 0) liveAudioChunks.push(ev.data);
      };
      recorder.onstop = async () => {
        const blob = new Blob(liveAudioChunks, { type: recorder.mimeType || "audio/webm" });
        stopLiveAudioRecorderOnly();
        if (!liveCallActive || blob.size < 600) return;
        const reader = new FileReader();
        reader.onload = () => {
          submitLiveInCallPrompt("", {
            data: reader.result,
            mime: blob.type || "audio/webm"
          });
        };
        reader.readAsDataURL(blob);
      };
      liveMediaRecorder = recorder;
      recorder.start();
      setLiveOrbState("listening");
      if (statusEl) {
        statusEl.textContent = isAr
          ? "🎙️ يسجّل الآن — اضغط زر المايك 🎙️ للإرسال فوراً"
          : "🎙️ Recording — tap 🎙️ to send";
      }
      setTimeout(() => {
        if (liveMediaRecorder === recorder && recorder.state === "recording") {
          recorder.stop();
        }
      }, 9000);
    } catch {
      stopLiveAudioRecorderOnly();
      if (statusEl) {
        statusEl.textContent = isAr
          ? "🎙️ يرجى السماح بالميكروفون أو الكتابة بالأسفل"
          : "🎙️ Mic permission needed — or type below";
      }
      setLiveOrbState("idle");
    }
  };

  const startLiveSpeechFallback = async () => {
    const isAr = state.lang === "ar";
    if (!liveCallActive || isLiveMicMuted || isLiveTurnBusy || isLiveSpeaking || isLiveSpeechPaused) return;
    stopLiveRecOnly();

    const statusEl = document.getElementById("liveStatusText");
    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec || liveUseAudioCaptureFallback) {
      updateLiveBadgeLabel("connected");
      if (!SpeechRec) liveUseAudioCaptureFallback = true;
      if (statusEl) {
        statusEl.textContent = isAr
          ? "🎙️ اضغط زر المايك للتسجيل والإرسال المباشر أو اكتب بالأسفل"
          : "🎙️ Tap Mic 🎙️ to record voice or type below";
      }
      setLiveOrbState("idle");
      return;
    }

    const hasMic = await ensureMicAccess();
    if (!liveCallActive || isLiveMicMuted || isLiveTurnBusy || isLiveSpeaking || isLiveSpeechPaused) return;
    if (!hasMic) {
      isLiveMicMuted = true;
      setLiveOrbState("idle");
      if (statusEl) {
        statusEl.textContent = isAr
          ? "🎙️ يرجى السماح بالميكروفون (أو اكتب رسالتك بالأسفل)"
          : "🎙️ Mic permission needed — or type below";
      }
      return;
    }

    const rec = new SpeechRec();
    rec.lang = isAr ? "ar-EG" : "en-US";
    rec.interimResults = true;
    rec.continuous = false;
    rec.maxAlternatives = 1;

    let finalSpoken = "";
    let committed = false;
    let silenceTimer = null;

    const commitTurnNow = () => {
      if (committed) return;
      const trimmed = finalSpoken.trim();
      if (!trimmed) return;
      committed = true;
      liveRecConsecutiveErrors = 0;
      if (silenceTimer) { clearTimeout(silenceTimer); silenceTimer = null; }
      stopLiveRecOnly();
      submitLiveInCallPrompt(trimmed);
    };

    updateLiveBadgeLabel("connected");
    setLiveOrbState("listening");
    if (statusEl) statusEl.textContent = isAr ? "🎙️ أستمع إليك الآن..." : "🎙️ Listening...";

    rec.onresult = (e) => {
      liveRecConsecutiveErrors = 0;
      let full = "";
      let hasFinal = false;
      for (let i = 0; i < e.results.length; i++) {
        full += e.results[i][0]?.transcript || "";
        if (e.results[i].isFinal) hasFinal = true;
      }
      if (full.trim()) {
        finalSpoken = full.trim();
      }
      const echo = document.getElementById("liveUserTranscript");
      if (echo && finalSpoken) {
        echo.textContent = `« ${finalSpoken} »`;
        echo.classList.remove("hidden");
      }
      if (silenceTimer) clearTimeout(silenceTimer);
      if (hasFinal && finalSpoken) {
        silenceTimer = setTimeout(commitTurnNow, 220);
      } else if (finalSpoken.length >= 2) {
        silenceTimer = setTimeout(commitTurnNow, 1050);
      }
    };

    rec.onend = () => {
      if (silenceTimer) { clearTimeout(silenceTimer); silenceTimer = null; }
      if (liveRec === rec) liveRec = null;
      if (!committed && finalSpoken.trim()) {
        commitTurnNow();
        return;
      }
      if (!committed && liveCallActive && !isLiveMicMuted && !isLiveTurnBusy && !isLiveSpeaking && !isLiveSpeechPaused) {
        scheduleLiveMicResume(320);
      }
    };

    rec.onerror = (ev) => {
      if (silenceTimer) { clearTimeout(silenceTimer); silenceTimer = null; }
      if (liveRec === rec) liveRec = null;
      const errCode = ev?.error || "";
      if (!committed && finalSpoken.trim() && errCode !== "not-allowed" && errCode !== "service-not-allowed") {
        commitTurnNow();
        return;
      }
      if (errCode === "not-allowed" || errCode === "service-not-allowed") {
        isLiveMicMuted = true;
        setLiveOrbState("idle");
        if (statusEl) {
          statusEl.textContent = isAr
            ? "🎙️ يرجى السماح بالميكروفون (أو اكتب رسالتك بالأسفل)"
            : "🎙️ Mic permission needed — or type below";
        }
        return;
      }
      if (errCode === "network" || errCode === "audio-capture") {
        liveRecConsecutiveErrors++;
        if (liveRecConsecutiveErrors >= 3 && hasValidPersonalApiKey()) {
          liveUseAudioCaptureFallback = true;
          if (statusEl) {
            statusEl.textContent = isAr
              ? "🎙️ اضغط زر المايك لتسجيل صوتك وإرساله مباشرة"
              : "🎙️ Tap Mic 🎙️ to record and send voice";
          }
          setLiveOrbState("idle");
          return;
        }
      } else if (errCode !== "aborted") {
        liveRecConsecutiveErrors = 0;
      }
      if (liveCallActive && !isLiveMicMuted && !isLiveTurnBusy && !isLiveSpeaking && !isLiveSpeechPaused) {
        scheduleLiveMicResume(errCode === "no-speech" ? 250 : 650);
      }
    };

    liveRec = rec;
    try {
      rec.start();
    } catch {
      liveRec = null;
      scheduleLiveMicResume(500);
    }
  };

  const startGeminiLiveWebSocket = async () => {
    liveCallActive = true;
    updateLiveBadgeLabel("connected");
    if (liveUseAudioCaptureFallback) {
      await startLiveAudioCaptureFallback();
    } else {
      await startLiveSpeechFallback();
    }
  };

  const openGeminiLiveFullscreen = async (autoStart = true) => {
    liveCallActive = true;
    isLiveTurnBusy = false;
    isLiveSpeaking = false;
    isLiveSpeechPaused = false;
    livePausedResumeText = "";
    liveSpokenFinishedChars = 0;
    liveUseAudioCaptureFallback = false;
    liveRecConsecutiveErrors = 0;
    syncDesktopLiveHud(true);
    openModal("geminiLiveModal");
    syncLiveUiControls();
    startLiveCallTimer();
    if (typeof window.__refreshDesktopDrawer === "function") window.__refreshDesktopDrawer();

    const liveStage = document.getElementById("liveRamsesStage");
    const liveOrb = document.getElementById("liveOrbVisual");
    const show3dLive = state.gem === "RAMSES";
    liveStage?.classList.toggle("hidden", !show3dLive);
    liveOrb?.classList.toggle("hidden", show3dLive);

    const liveMv = document.getElementById("liveRamsesModelViewer");
    if (liveMv && show3dLive) {
      const applyLiveSrc = (resolved) => {
        enforceLockedNoZoomNoAutoRotate(liveMv, true);
        if (resolved) wakeModelViewer(liveMv, resolved);
        const reframeLive = () => {
          enforceLockedNoZoomNoAutoRotate(liveMv, true);
          syncModelViewerViewport(liveMv);
          if (liveMv.loaded) {
            if (typeof liveMv.dismissPoster === "function") liveMv.dismissPoster();
            playRamsesAnimation(["Idle_Normal", "Idle", "Listen_Attentive"], { loop: true, targetIds: ["liveRamsesModelViewer"] });
          }
        };
        requestAnimationFrame(reframeLive);
        setTimeout(reframeLive, 90);
        setTimeout(reframeLive, 280);
      };
      const syncLive = resolveModelUrl(SOLE_RAMSES_MODEL_PATH);
      applyLiveSrc(syncLive);
      if (!syncLive) {
        resolveModelUrlAsync(SOLE_RAMSES_MODEL_PATH).then(applyLiveSrc).catch(() => {});
      }
    }

    const isAr = state.lang === "ar";
    const statusEl = document.getElementById("liveStatusText");
    if (statusEl) {
      statusEl.textContent = isAr
        ? "متصل بجلسة الصوت الحية • تحدّث أو اكتب بالأسفل"
        : "Live Session Ready • Speak, type, or attach files";
    }

    if (autoStart) {
      isLiveMicMuted = false;
      if (!isLiveSpeakerMuted) {
        const greet = state.gem === "GEMINI_DEFAULT"
          ? (isAr ? "أهلاً بك، تفضّل بالتحدث." : "Welcome, go ahead and speak.")
          : (isAr ? "أهلاً بك، تفضّل بسؤالك." : "Welcome, go ahead and ask.");
        lastLiveSpokenReply = greet;
        isLiveSpeaking = true;
        setLiveOrbState("speaking");
        if (statusEl) statusEl.textContent = isAr ? "🔊 يتحدث الآن..." : "🔊 Speaking...";
        let greetingDone = false;
        const finishGreetingToListen = () => {
          if (greetingDone || !liveCallActive) return;
          greetingDone = true;
          isLiveSpeaking = false;
          if (!isLiveMicMuted && !isLiveSpeechPaused && !isLiveTurnBusy) {
            startLiveSpeechFallback();
          } else {
            setLiveOrbState("idle");
          }
        };
        speakText(greet, {
          queue: false,
          fromGesture: true,
          onEnd: finishGreetingToListen
        });
        setTimeout(finishGreetingToListen, 3500);
      } else {
        await startGeminiLiveWebSocket();
      }
    } else {
      setLiveOrbState("idle");
    }
  };

  document.getElementById("liveOrbBtn")?.addEventListener("click", () => {
    openGeminiLiveFullscreen(true);
  });

  document.getElementById("liveGenderToggleBtn")?.addEventListener("click", () => {
    state.voiceGender = state.voiceGender === "MALE" ? "FEMALE" : "MALE";
    safeSetStorage(STORAGE_KEYS.VOICE_GENDER, state.voiceGender);
    applyThemeAndLanguage();
    syncLiveUiControls();
  });

  document.getElementById("liveLangToggleBtn")?.addEventListener("click", () => {
    state.lang = state.lang === "ar" ? "en" : "ar";
    safeSetStorage(STORAGE_KEYS.LANG, state.lang);
    applyThemeAndLanguage();
    renderAll();
    checkPermissionsStatus();
    syncLiveUiControls();
  });

  document.getElementById("liveSpeakerToggleBtn")?.addEventListener("click", () => {
    isLiveSpeakerMuted = !isLiveSpeakerMuted;
    if (isLiveSpeakerMuted) interruptLivePlayback(true, false);
    syncLiveUiControls();
  });

  document.getElementById("liveAttachFileBtn")?.addEventListener("click", () => {
    document.getElementById("liveFileInput")?.click();
  });

  document.getElementById("clearLiveAttachmentBtn")?.addEventListener("click", () => {
    liveAttachment = null;
    renderLiveAttachmentPill();
  });

  document.getElementById("liveFileInput")?.addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.type?.startsWith("image/")) {
      const reader = new FileReader();
      reader.onload = () => {
        liveAttachment = {
          kind: "image",
          name: file.name,
          mime: file.type || "image/jpeg",
          dataUrl: reader.result
        };
        renderLiveAttachmentPill();
      };
      reader.readAsDataURL(file);
    } else {
      const rawText = await file.text().catch(() => "");
      const clean = rawText.replace(/[^\x20-\x7E\u0600-\u06FF\n\r\t]/g, " ").replace(/\s+/g, " ").trim();
      liveAttachment = {
        kind: "file",
        name: file.name,
        mime: file.type || "text/plain",
        textContent: clean || `[Binary or PDF document: ${file.name}, ${file.size} bytes]`
      };
      renderLiveAttachmentPill();
    }
    e.target.value = "";
  });

  document.getElementById("liveComposerForm")?.addEventListener("submit", (e) => {
    e.preventDefault();
    unlockSpeechSynthesisSync(true);
    submitLiveInCallPrompt(document.getElementById("liveChatInput")?.value || "");
  });

  const liveChatInputEl = document.getElementById("liveChatInput");
  if (liveChatInputEl) {
    liveChatInputEl.addEventListener("input", () => {
      liveChatInputEl.style.height = "auto";
      liveChatInputEl.style.height = `${Math.min(96, Math.max(28, liveChatInputEl.scrollHeight || 28))}px`;
    });
    liveChatInputEl.addEventListener("keydown", (e) => {
      if ((e.key === "Enter" || e.keyCode === 13) && !e.shiftKey) {
        e.preventDefault();
        unlockSpeechSynthesisSync(true);
        submitLiveInCallPrompt(liveChatInputEl.value);
      }
    });
  }

  document.getElementById("liveMicToggleBtn")?.addEventListener("click", async () => {
    const isAr = state.lang === "ar";
    isLiveSpeechPaused = false;
    livePausedResumeText = "";
    if (liveUseAudioCaptureFallback) {
      await startLiveAudioCaptureFallback();
      return;
    }
    if (isLiveSpeaking || window.speechSynthesis?.speaking) {
      isLiveMicMuted = false;
      interruptLivePlayback(true, false);
      return;
    }
    if (!isLiveMicMuted && (liveRec || liveRecRestartTimer)) {
      isLiveMicMuted = true;
      stopLiveRecOnly();
      setLiveOrbState("idle");
      document.getElementById("liveStatusText").textContent = isAr ? "تم إيقاف الميكروفون مؤقتاً • اضغط 🎙️ للتحدث" : "Mic paused • Tap 🎙️ to speak";
      return;
    }
    isLiveMicMuted = false;
    await startGeminiLiveWebSocket();
  });

  // Keyboard Escape & Hardware Back Navigation Support
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      const overlay = document.getElementById("modalOverlay");
      if (overlay && !overlay.classList.contains("hidden")) {
        stopGeminiLiveSession();
        closeAllModals();
        return;
      }
      const ws = document.getElementById("desktopWorkspace");
      if (ws) {
        ws.classList.remove("sidebar-expanded");
        ws.classList.remove("mobile-cc-open");
        document.getElementById("desktopDrawerBackdrop")?.classList.remove("open");
        document.getElementById("mobileCcTriggerBtn")?.setAttribute("aria-expanded", "false");
        document.getElementById("ccExpandToggleBtn")?.setAttribute("aria-expanded", "false");
      }
    }
  });
  window.addEventListener("popstate", () => {
    const overlay = document.getElementById("modalOverlay");
    if (overlay && !overlay.classList.contains("hidden")) {
      stopGeminiLiveSession();
      closeAllModals(true);
    }
  });
  const stopLiveModal = () => {
    stopGeminiLiveSession();
    closeAllModals();
  };
  document.getElementById("liveEndCallBtn")?.addEventListener("click", stopLiveModal);
  document.getElementById("liveCloseBtn")?.addEventListener("click", stopLiveModal);

  // Resizable Mobile Vertical Split Handle (if present)
  const handle = document.getElementById("splitDragHandle");
  const hero = document.getElementById("heroStageSection");
  if (handle && hero) {
    let dragging = false;
    let startY = 0;
    let startH = 270;
    handle.addEventListener("pointerdown", (e) => {
      dragging = true;
      startY = e.clientY;
      startH = hero.getBoundingClientRect().height;
      handle.setPointerCapture?.(e.pointerId);
    });
    handle.addEventListener("pointermove", (e) => {
      if (!dragging) return;
      const nextH = Math.max(150, Math.min(window.innerHeight * 0.56, startH + (e.clientY - startY)));
      document.documentElement.style.setProperty("--hero-height", `${Math.round(nextH)}px`);
      syncModelViewerViewport(document.getElementById("ramsesModelViewer"));
    });
    handle.addEventListener("pointerup", () => {
      dragging = false;
      syncModelViewerViewport(document.getElementById("ramsesModelViewer"));
    });
  }

  // Resizable Desktop Horizontal Split Divider (if present)
  const deskDiv = document.getElementById("desktopSplitDivider");
  if (deskDiv && hero) {
    let deskDrag = false;
    let startX = 0;
    let startW = 460;
    deskDiv.addEventListener("pointerdown", (e) => {
      deskDrag = true;
      startX = e.clientX;
      startW = hero.getBoundingClientRect().width;
      deskDiv.setPointerCapture?.(e.pointerId);
    });
    deskDiv.addEventListener("pointermove", (e) => {
      if (!deskDrag) return;
      const delta = startX - e.clientX;
      const parentW = hero.parentElement?.getBoundingClientRect().width || window.innerWidth;
      const nextPct = Math.max(24, Math.min(54, ((startW + delta) / parentW) * 100));
      document.documentElement.style.setProperty("--hero-desktop-width", `${nextPct.toFixed(1)}%`);
      syncModelViewerViewport(document.getElementById("ramsesModelViewer"));
    });
    deskDiv.addEventListener("pointerup", () => {
      deskDrag = false;
      syncModelViewerViewport(document.getElementById("ramsesModelViewer"));
    });
  }

  // Handle manifest shortcut deep links (?action=...)
  try {
    const actionParam = new URLSearchParams(window.location.search).get("action");
    if (actionParam === "new_chat") createNewSession(true);
    else if (actionParam === "deep_research") { state.deepResearchMode = true; renderComposerPills(); }
    else if (actionParam === "live_voice") openGeminiLiveFullscreen(false);
  } catch {}

  // =========================================================================
  // UNIFIED BLACK LIQUID GLASS SHELL — ANDROID CONTROL CENTER IN #desktopControlCenter
  // =========================================================================
  const desktopWorkspace = document.getElementById("desktopWorkspace");
  const desktopControlCenter = document.getElementById("desktopControlCenter");
  const androidControlCenterBody = document.getElementById("androidControlCenterBody");
  const ccExpandToggleBtn = document.getElementById("ccExpandToggleBtn");
  const ccRailBtns = Array.from(document.querySelectorAll("#desktopWidgetList [data-cc-rail]"));
  const desktopDrawerBackdrop = document.getElementById("desktopDrawerBackdrop");
  const mobileCcTriggerBtn = document.getElementById("mobileCcTriggerBtn");
  const desktopPlusBtn = document.getElementById("desktopPlusBtn");
  const desktopPlusMenu = document.getElementById("desktopPlusMenu");
  const desktopMsgInput = document.getElementById("desktopMessageInput");
  const desktopGlbInput = document.getElementById("desktopGlbFileInput");

  const desktopState = {
    keyLight: 122,
    cameraZoom: 50,
    glassBlur: 28,
    chatExpanded: false,
    stageVisible: true,
    inline3dOpen: false
  };

  const resetDesktopRamsesView = () => {
    const mv = document.getElementById("ramsesModelViewer");
    if (!mv) return;
    enforceLockedNoZoomNoAutoRotate(mv, false);
    mv.setAttribute("camera-orbit", "0deg 84deg 4.05m");
    mv.setAttribute("camera-target", "0m 0.925m 0m");
    mv.setAttribute("field-of-view", "24deg");
    if (typeof mv.resetTurntableRotation === "function") mv.resetTurntableRotation();
    if (typeof mv.jumpCameraToGoal === "function") mv.jumpCameraToGoal();
  };

  const isControlCenterOpen = () => {
    if (!desktopWorkspace) return false;
    return window.innerWidth < 960
      ? desktopWorkspace.classList.contains("mobile-cc-open")
      : desktopWorkspace.classList.contains("sidebar-expanded");
  };

  const closeControlCenter = () => {
    desktopWorkspace?.classList.remove("sidebar-expanded");
    desktopWorkspace?.classList.remove("mobile-cc-open");
    desktopDrawerBackdrop?.classList.remove("open");
    mobileCcTriggerBtn?.setAttribute("aria-expanded", "false");
    ccExpandToggleBtn?.setAttribute("aria-expanded", "false");
  };

  const openControlCenter = () => {
    renderAndroidControlCenter();
    if (window.innerWidth < 960) {
      desktopWorkspace?.classList.add("mobile-cc-open");
      desktopDrawerBackdrop?.classList.add("open");
      mobileCcTriggerBtn?.setAttribute("aria-expanded", "true");
    } else {
      desktopWorkspace?.classList.add("sidebar-expanded");
      ccExpandToggleBtn?.setAttribute("aria-expanded", "true");
    }
  };

  const toggleControlCenter = () => {
    if (isControlCenterOpen()) closeControlCenter();
    else openControlCenter();
  };

  function renderAndroidControlCenter() {
    if (!androidControlCenterBody) return;
    const prevScroll = androidControlCenterBody.scrollTop || 0;
    const isAr = state.lang === "ar";
    const mv = document.getElementById("ramsesModelViewer");
    const totalBooks = state.bundledBooks.length + state.customBooks.length || 18;
    const totalSessions = state.sessions.length || 0;
    const hasKey = hasValidPersonalApiKey();
    const activeUser = state.firebaseUser;

    const accountTitle = activeUser
      ? (activeUser.displayName || "Google User")
      : (isAr ? "حساب ضيف • 1.5M توكن" : "Guest • 1.5M Free Tokens");
    const accountSub = activeUser
      ? (activeUser.email || (hasKey ? (isAr ? "مفتاح AI Studio نشط • مزامنة سحابية" : "AI Studio Key + Cloud Sync Active") : "Google Sync Active"))
      : (hasKey
          ? (isAr ? "مفتاح Google AI Studio الشخصي مفعّل" : "Personal Google AI Studio Key Active")
          : (isAr ? "اضغط لإدخال مفتاح AI Studio أو الدخول عبر Google" : "Tap to add AI Studio key or Google Sync"));

    const notifBadgeText = ("Notification" in window)
      ? (Notification.permission === "granted"
          ? (isAr ? "الإشعارات: مفعّلة ✓" : "Alerts: Allowed ✓")
          : (Notification.permission === "denied"
              ? (isAr ? "الإشعارات: مرفوضة" : "Alerts: Blocked")
              : (isAr ? "الإشعارات: عند الطلب" : "Alerts: Ask")))
      : (isAr ? "الإشعارات: غير مدعومة" : "Alerts: N/A");

    const micBadgeText = state.micPermissionState === "granted"
      ? (isAr ? "الميكروفون: مفعّل ✓" : "Mic: Allowed ✓")
      : state.micPermissionState === "denied"
        ? (isAr ? "الميكروفون: مرفوض" : "Mic: Blocked")
        : (isAr ? "الميكروفون: عند الاستخدام" : "Mic: On Demand");

    const sortedRecent = [...state.sessions]
      .sort((a, b) => (Boolean(b.isPinned) - Boolean(a.isPinned)) || (b.updatedAt - a.updatedAt))
      .slice(0, 4);

    const recentHtml = sortedRecent.length === 0
      ? `<div style="font-size:11.5px;color:var(--desktop-text-muted);text-align:center;padding:8px 0;">${isAr ? "لا توجد محادثات محفوظة بعد" : "No saved chats yet"}</div>`
      : sortedRecent.map((s) => {
          const isAct = s.id === state.currentSessionId;
          return `
            <div class="cc-recent-item ${isAct ? "active" : ""}">
              <button type="button" class="cc-recent-title" data-cc-select-session="${escapeHtml(s.id)}">${s.isPinned ? "📌 " : "💬 "}${escapeHtml(s.title || (isAr ? "محادثة جديدة" : "New Chat"))}</button>
              <button type="button" class="cc-mini-icon-btn" data-cc-pin-session="${escapeHtml(s.id)}" title="${isAr ? "تثبيت" : "Pin"}" aria-label="Pin">${s.isPinned ? "📌" : "📍"}</button>
              <button type="button" class="cc-mini-icon-btn" data-cc-del-session="${escapeHtml(s.id)}" title="${isAr ? "حذف" : "Delete"}" aria-label="Delete">🗑️</button>
            </div>
          `;
        }).join("");

    const switchMarkup = (id, checked, labelText) => `
      <button type="button" class="cc-switch ${checked ? "on" : ""}" id="${id}" role="switch" aria-checked="${Boolean(checked)}" aria-label="${escapeHtml(labelText)}">
        <span class="cc-switch-knob"></span>
      </button>
    `;

    const availAnims = (mv && Array.isArray(mv.availableAnimations) && mv.availableAnimations.length)
      ? mv.availableAnimations
      : ["Idle", "Idle_Normal", "Wave_Hello", "Explain_OpenHands", "Explain_Teacher", "Think_HandOnChin", "Listen_Attentive", "Happy_Clap", "Dance_Victory", "HeroStance"];
    const curAnim = mv?.getAttribute("animation-name") || "Idle";
    const animOptsHtml = availAnims.map((name) =>
      `<option value="${escapeHtml(name)}" ${name === curAnim ? "selected" : ""}>${escapeHtml(name)}</option>`
    ).join("");

    const sub3dHtml = desktopState.inline3dOpen ? `
      <div class="cc-sub-3d-panel">
        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>👁️ ${isAr ? "إظهار مسرح التمثال 3D" : "Show 3D Stage"}</strong>
            <small>${isAr ? "عرض أو طي منطقة المجسم" : "Expand or collapse 3D canvas"}</small>
          </div>
          ${switchMarkup("ccStageToggleBtn", desktopState.stageVisible, "3D Stage Visibility")}
        </div>
        <div class="control-group">
          <div class="control-row"><span>🎭 ${isAr ? "الحركة والأنيميشن" : "Character Animation"}</span><span class="val">${availAnims.length}</span></div>
          <select class="cc-anim-select" id="dAnimSelect" aria-label="Select 3D Animation">${animOptsHtml}</select>
        </div>
        <div class="chip-grid">
          <button type="button" class="glass-chip" data-cc-anim="Wave_Hello">👋 ${isAr ? "تحية" : "Wave"}</button>
          <button type="button" class="glass-chip" data-cc-anim="Explain_Teacher">🗣️ ${isAr ? "شرح" : "Explain"}</button>
          <button type="button" class="glass-chip" data-cc-anim="Think_HandOnChin">🤔 ${isAr ? "تفكير" : "Think"}</button>
          <button type="button" class="glass-chip" data-cc-anim="Happy_Clap">👏 ${isAr ? "تصفيق" : "Clap"}</button>
          <button type="button" class="glass-chip" data-cc-anim="Idle">🧘 ${isAr ? "هدوء" : "Idle"}</button>
        </div>
        <div class="control-group">
          <div class="control-row"><span>☀️ ${isAr ? "شدة الإضاءة" : "Key Light Exposure"}</span><span class="val" id="dValLight">${desktopState.keyLight}%</span></div>
          <input type="range" class="glass-slider" id="dSliderLight" min="40" max="200" value="${desktopState.keyLight}">
        </div>
        <div class="chip-grid">
          <button type="button" class="glass-chip" id="ccResetCamBtn">⟲ ${isAr ? "إعادة ضبط المنظور" : "Reset View"}</button>
          <button type="button" class="glass-chip" id="dLoadGlbBtn">🗿 ${isAr ? "ملف .GLB" : "Load .GLB"}</button>
        </div>
        <div style="font-size:11px;color:var(--desktop-text-muted);text-align:center;">👆 ${isAr ? "التدوير باللمس فقط • التكبير والدوران التلقائي معطّلان" : "Touch drag rotation only • Zoom & auto-orbit off"}</div>
      </div>
    ` : "";

    const avatarSrc = resolveAvatarUrl();

    androidControlCenterBody.innerHTML = `
      <div class="cc-drawer-header">
        <div class="cc-drawer-brand">
          <img src="${avatarSrc}" alt="Ask Ramses" class="cc-drawer-logo" />
          <div class="cc-drawer-brand-copy">
            <strong>${isAr ? "اسأل رمسيس" : "Ask Ramses"}</strong>
            <small>${isAr ? "مركز تحكم الذكاء الملكي" : "Royal AI Control Center"}</small>
          </div>
        </div>
        <button type="button" class="cc-close-circle" id="ccCloseBtn" aria-label="${isAr ? "إغلاق مركز التحكم" : "Close Control Center"}" title="${isAr ? "إغلاق" : "Close"}">✕</button>
      </div>

      <div class="cc-divider"></div>

      <button type="button" class="cc-account-card" id="ccAccountCard">
        <span class="cc-account-avatar">${buildProfileAvatarHtml(activeUser)}</span>
        <span class="cc-account-meta">
          <strong>${escapeHtml(accountTitle)}</strong>
          <small>${escapeHtml(accountSub)}</small>
        </span>
        <span style="color:var(--desktop-text-muted);font-size:16px;">›</span>
      </button>

      <div class="cc-quick-grid">
        <button type="button" class="cc-action-btn gold-rim" id="ccNewChatBtn">＋ ${isAr ? "محادثة جديدة" : "New Chat"}</button>
        <button type="button" class="cc-action-btn" id="ccHistoryBtn">📜 ${isAr ? "السجل" : "History"} (${totalSessions})</button>
      </div>

      <div class="cc-section">
        <div class="cc-section-head"><span>${isAr ? "الشخصية النشطة (Persona)" : "Active Persona"}</span><span>${state.gem === "RAMSES" ? "👑 3D" : "✦ Blue"}</span></div>
        <div class="cc-segmented">
          <button type="button" class="cc-persona-btn ${state.gem === "RAMSES" ? "active" : ""}" data-gem-mode="RAMSES">
            <img src="${avatarSrc}" alt="Ramses" />
            <span>${isAr ? "اسأل رمسيس" : "Ask Ramses"}</span>
          </button>
          <button type="button" class="cc-persona-btn ${state.gem !== "RAMSES" ? "gemini-active" : ""}" data-gem-mode="GEMINI_DEFAULT">
            <span style="font-size:18px;width:26px;text-align:center;">✦</span>
            <span>Gemini</span>
          </button>
        </div>
      </div>

      <div class="cc-section">
        <div class="cc-section-head"><span>${isAr ? "المكالمة الصوتية الحية (Live)" : "Live Voice & Speech"}</span></div>
        <div class="waveform-bars" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i><i></i></div>
        <button type="button" class="cc-action-btn gold-rim" id="ccStartLiveBtn">${liveCallActive ? (isAr ? "🔴 إنهاء المكالمة الحية" : "🔴 End Live Call") : (isAr ? "📞 مكالمة صوتية حية (Live)" : "📞 Start Live Voice Call")}</button>
        <div class="cc-segmented">
          <button type="button" class="cc-seg-btn ${state.voiceGender === "MALE" ? "active" : ""}" id="ccVoiceMaleBtn">👨 ${isAr ? "صوت رجل" : "Male"}</button>
          <button type="button" class="cc-seg-btn ${state.voiceGender === "FEMALE" ? "active" : ""}" id="ccVoiceFemaleBtn">👩 ${isAr ? "صوت امرأة" : "Female"}</button>
        </div>
        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>🔊 ${isAr ? "النطق التلقائي للردود" : "Auto-Speak Replies"}</strong>
            <small>${isAr ? "قراءة الإجابات صوتياً تلقائياً" : "Speak AI answers aloud"}</small>
          </div>
          ${switchMarkup("ccAutoSpeakBtn", state.autoSpeak, "Auto-Speak Replies")}
        </div>
      </div>

      <div class="cc-section">
        <div class="cc-section-head"><span>${isAr ? "الأدوات والمكتبة والآثار" : "Tools, 3D & Library"}</span></div>
        <button type="button" class="cc-row-btn" id="ccToggle3dPanelBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🗿</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "معرض الآثار والتحكم 3D" : "3D Artifacts & Lighting"}</strong>
              <small>${desktopState.inline3dOpen ? (isAr ? "اضغط للإخفاء • إضاءة وكاميرا" : "Tap to collapse 3D controls") : (isAr ? "الإضاءة، الكاميرا، واستيراد .GLB" : "Exposure, zoom, reset & .GLB")}</small>
            </span>
          </span>
          <span style="color:var(--desktop-gold-accent);font-size:13px;">${desktopState.inline3dOpen ? "▴" : "▾"}</span>
        </button>
        ${sub3dHtml}

        <button type="button" class="cc-row-btn" id="ccOpenKnowledgeBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">📚</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "إدارة الكتب والـ PDF (RAG)" : "Manage PDF & RAG Library"}</strong>
              <small>${totalBooks}+ ${isAr ? "كتاباً مفهرساً محلياً" : "indexed volumes + uploads"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <button type="button" class="cc-row-btn" id="ccUploadBookBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">📄</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "رفع كتاب أو مستند جديد" : "Upload Custom Book / PDF"}</strong>
              <small>${isAr ? "استيعاب فوري في البحث العميق" : "Local RAG ingestion"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <button type="button" class="cc-row-btn" id="ccOpenQuizBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🏛️</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "اختبار رمسيس الفرعوني" : "Pharaonic Knowledge Quiz"}</strong>
              <small>${isAr ? "اختبر معلوماتك الملكية" : "Challenge yourself"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <button type="button" class="cc-row-btn" id="ccOpenBookmarksBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🔖</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "الاقتباسات والمحفوظات" : "Saved Bookmarks"}</strong>
              <small>${state.bookmarks.length} ${isAr ? "مقتبس محفوظ" : "saved items"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <button type="button" class="cc-row-btn" id="ccExportPdfBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🖨️</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "تصدير المحادثة كملف PDF" : "Export Chat as PDF"}</strong>
              <small>${isAr ? "طباعة أو حفظ المحادثة كاملة" : "Save full conversation"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <button type="button" class="cc-row-btn" id="ccOpenDevStudioBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🛠️</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "تطوير البرنامج (Dev Studio)" : "AI Dev Studio"}</strong>
              <small>${isAr ? "ضبط عمق البحث والأوامر المخصصة" : "Tune RAG weight & directives"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>
      </div>

      <div class="cc-section">
        <div class="cc-section-head"><span>${isAr ? "تفضيلات النظام والواجهة" : "System Preferences"}</span></div>
        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>${state.theme === "light" ? "☀️" : "🌙"} ${isAr ? "المظهر الزجاجي" : "Liquid Glass Theme"}</strong>
            <small>${state.theme === "light" ? (isAr ? "كريستالي فاتح (Light)" : "Crystal Light") : (isAr ? "أسود ليلي زجاجي (Dark)" : "Obsidian Dark")}</small>
          </div>
          ${switchMarkup("ccThemeSwitchBtn", state.theme === "light", "Toggle Light or Dark Theme")}
        </div>

        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>🌐 ${isAr ? "البحث المباشر والكتب (RAG)" : "Live Web & Book Search"}</strong>
            <small>${state.webSearch ? (isAr ? "مفعّل • مصادر الكتب والويب" : "On • Live sources") : (isAr ? "معطّل • استجابة سريعة" : "Off • Fast mode")}</small>
          </div>
          ${switchMarkup("ccWebSearchBtn", state.webSearch, "Live Search Toggle")}
        </div>

        <button type="button" class="cc-row-btn" id="ccLangBtn">
          <span class="cc-row-left">
            <span class="cc-row-badge">🗺️</span>
            <span class="cc-row-copy">
              <strong>${isAr ? "اللغة: العربية" : "Language: English"}</strong>
              <small>${isAr ? "اضغط للتبديل إلى English" : "Tap to switch to العربية"}</small>
            </span>
          </span>
          <span style="color:var(--desktop-text-muted);">›</span>
        </button>

        <div class="control-group" style="padding:2px 4px;">
          <div class="control-row"><span>💧 ${isAr ? "ضبابية الزجاج" : "Glass Blur"}</span><span class="val" id="dValBlur">${desktopState.glassBlur}px</span></div>
          <input type="range" class="glass-slider" id="dSliderBlur" min="10" max="45" value="${desktopState.glassBlur}">
        </div>
      </div>

      <div class="cc-section">
        <div class="cc-section-head"><span>${isAr ? "الإشعارات وأذونات النظام" : "Notifications & Permissions"}</span></div>
        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>🔔 ${isAr ? "تنبيهات رمسيس الذكية" : "Smart Response Alerts"}</strong>
            <small>${isAr ? "تنبيه عند جهوز الرد" : "Notify on completion"}</small>
          </div>
          ${switchMarkup("ccNotifBtn", state.notifEnabled, "Smart Notifications")}
        </div>
        <div class="cc-switch-row">
          <div class="cc-row-copy">
            <strong>🕯️ ${isAr ? "حكمة اليوم الفرعونية" : "Daily Pharaoh Wisdom"}</strong>
            <small>${isAr ? "تنبيه يومي بحكمة ملكية" : "Daily wisdom alert"}</small>
          </div>
          ${switchMarkup("ccDailyWisdomBtn", state.dailyWisdom, "Daily Wisdom")}
        </div>
        <div class="cc-perm-badges">
          <span class="cc-perm-pill" id="ccPermNotifBadge">${notifBadgeText}</span>
          <span class="cc-perm-pill" id="ccPermMicBadge">${micBadgeText}</span>
        </div>
        <div class="cc-quick-grid">
          <button type="button" class="cc-action-btn" id="ccTestNotifBtn">🔔 ${isAr ? "تجربة إشعار" : "Test Alert"}</button>
          <button type="button" class="cc-action-btn" id="ccGrantPermsBtn">🛡️ ${isAr ? "طلب الأذونات" : "Grant Perms"}</button>
        </div>
      </div>

      <div class="cc-section">
        <div class="cc-section-head">
          <span>${isAr ? "أحدث المحادثات" : "Recent Chats"}</span>
          <span style="display:flex;gap:8px;align-items:center;">
            <button type="button" id="ccViewAllHistoryBtn" style="color:var(--desktop-text-primary);font-size:11px;font-weight:600;">${isAr ? "عرض الكل" : "All"}</button>
            ${state.sessions.length ? `<button type="button" id="ccClearAllChatsBtn" style="color:#ff6b6b;font-size:11px;font-weight:600;">${isAr ? "مسح الكل" : "Clear"}</button>` : ""}
          </span>
        </div>
        ${recentHtml}
      </div>

      <div class="cc-drawer-footer">Developed by Ahmed Tarck</div>
    `;

    androidControlCenterBody.scrollTop = prevScroll;

    // Bind every interactive element inside Android Control Center
    document.getElementById("ccCloseBtn")?.addEventListener("click", (e) => {
      e.stopPropagation();
      closeControlCenter();
    });

    document.getElementById("ccAccountCard")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openModal("accountApiModal");
    });

    document.getElementById("ccNewChatBtn")?.addEventListener("click", () => {
      createNewSession(true);
      if (window.innerWidth < 960) closeControlCenter();
    });

    document.getElementById("ccHistoryBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openHistoryArchiveModal();
    });

    document.getElementById("ccViewAllHistoryBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openHistoryArchiveModal();
    });

    document.getElementById("ccClearAllChatsBtn")?.addEventListener("click", () => {
      state.sessions = [];
      state.messagesBySession = {};
      saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
      saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
      createNewSession(true);
      renderAndroidControlCenter();
    });

    androidControlCenterBody.querySelectorAll("[data-cc-select-session]").forEach((b) => {
      b.addEventListener("click", () => {
        const sid = b.getAttribute("data-cc-select-session");
        selectSession(sid);
        if (window.innerWidth < 960) closeControlCenter();
      });
    });

    androidControlCenterBody.querySelectorAll("[data-cc-pin-session]").forEach((b) => {
      b.addEventListener("click", (ev) => {
        ev.stopPropagation();
        const sid = b.getAttribute("data-cc-pin-session");
        const sess = state.sessions.find((x) => x.id === sid);
        if (sess) {
          sess.isPinned = !sess.isPinned;
          saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
          renderAll();
        }
      });
    });

    androidControlCenterBody.querySelectorAll("[data-cc-del-session]").forEach((b) => {
      b.addEventListener("click", (ev) => {
        ev.stopPropagation();
        const sid = b.getAttribute("data-cc-del-session");
        state.sessions = state.sessions.filter((x) => x.id !== sid);
        delete state.messagesBySession[sid];
        saveJson(STORAGE_KEYS.SESSIONS, state.sessions);
        saveJson(STORAGE_KEYS.MESSAGES, state.messagesBySession);
        if (state.currentSessionId === sid) createNewSession(true);
        else renderAll();
      });
    });

    androidControlCenterBody.querySelectorAll("[data-gem-mode]").forEach((b) => {
      b.addEventListener("click", () => {
        state.gem = b.getAttribute("data-gem-mode");
        safeSetStorage(STORAGE_KEYS.GEM, state.gem);
        applyThemeAndLanguage();
      });
    });

    document.getElementById("ccStartLiveBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      if (liveCallActive) {
        stopGeminiLiveSession();
        closeAllModals();
      } else {
        openGeminiLiveFullscreen(true);
      }
    });

    document.getElementById("ccVoiceMaleBtn")?.addEventListener("click", () => {
      state.voiceGender = "MALE";
      safeSetStorage(STORAGE_KEYS.VOICE_GENDER, "MALE");
      applyThemeAndLanguage();
    });

    document.getElementById("ccVoiceFemaleBtn")?.addEventListener("click", () => {
      state.voiceGender = "FEMALE";
      safeSetStorage(STORAGE_KEYS.VOICE_GENDER, "FEMALE");
      applyThemeAndLanguage();
    });

    document.getElementById("ccAutoSpeakBtn")?.addEventListener("click", () => {
      state.autoSpeak = !state.autoSpeak;
      safeSetStorage(STORAGE_KEYS.AUTO_SPEAK, String(state.autoSpeak));
      applyThemeAndLanguage();
    });

    document.getElementById("ccToggle3dPanelBtn")?.addEventListener("click", () => {
      desktopState.inline3dOpen = !desktopState.inline3dOpen;
      renderAndroidControlCenter();
    });

    document.getElementById("ccStageToggleBtn")?.addEventListener("click", () => {
      desktopState.stageVisible = !desktopState.stageVisible;
      desktopWorkspace?.classList.toggle("mobile-chat-expanded", !desktopState.stageVisible);
      if (window.innerWidth >= 960 && desktopWorkspace) {
        desktopWorkspace.style.gridTemplateColumns = desktopState.stageVisible
          ? ""
          : "var(--desktop-sidebar-width) 0px minmax(0, 1fr)";
      }
      renderAndroidControlCenter();
    });

    document.getElementById("dSliderLight")?.addEventListener("input", (e) => {
      desktopState.keyLight = Number(e.target.value);
      const lbl = document.getElementById("dValLight");
      if (lbl) lbl.textContent = `${desktopState.keyLight}%`;
      if (mv) mv.setAttribute("exposure", (desktopState.keyLight / 100).toFixed(2));
    });

    document.getElementById("ccResetCamBtn")?.addEventListener("click", () => {
      resetDesktopRamsesView();
      showDynamicIsland("🗿", isAr ? "تمت إعادة ضبط الكاميرا" : "Camera view reset");
    });

    document.getElementById("dLoadGlbBtn")?.addEventListener("click", () => desktopGlbInput?.click());

    document.getElementById("dAnimSelect")?.addEventListener("change", (e) => {
      const anim = e.target.value;
      playRamsesAnimation([anim], { loop: true });
    });

    androidControlCenterBody.querySelectorAll("[data-cc-anim]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const anim = btn.getAttribute("data-cc-anim");
        playRamsesAnimation([anim], { loop: true });
        const sel = document.getElementById("dAnimSelect");
        if (sel && mv?.getAttribute("animation-name")) sel.value = mv.getAttribute("animation-name");
      });
    });

    document.getElementById("ccOpenKnowledgeBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openKnowledgeHub();
    });
    document.getElementById("ccUploadBookBtn")?.addEventListener("click", () => {
      document.getElementById("bookFileInput")?.click();
    });
    document.getElementById("ccOpenQuizBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openQuizModal();
    });
    document.getElementById("ccOpenBookmarksBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openBookmarksModal();
    });
    document.getElementById("ccExportPdfBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      window.print();
    });
    document.getElementById("ccOpenDevStudioBtn")?.addEventListener("click", () => {
      if (window.innerWidth < 960) closeControlCenter();
      openDevStudioModal();
    });

    document.getElementById("ccThemeSwitchBtn")?.addEventListener("click", () => {
      state.theme = state.theme === "light" ? "dark" : "light";
      safeSetStorage(STORAGE_KEYS.THEME, state.theme);
      applyThemeAndLanguage();
    });

    document.getElementById("ccWebSearchBtn")?.addEventListener("click", () => {
      state.webSearch = !state.webSearch;
      safeSetStorage(STORAGE_KEYS.WEB_SEARCH, String(state.webSearch));
      applyThemeAndLanguage();
    });

    document.getElementById("ccLangBtn")?.addEventListener("click", () => {
      state.lang = state.lang === "ar" ? "en" : "ar";
      safeSetStorage(STORAGE_KEYS.LANG, state.lang);
      applyThemeAndLanguage();
      renderAll();
      checkPermissionsStatus();
    });

    document.getElementById("dSliderBlur")?.addEventListener("input", (e) => {
      desktopState.glassBlur = Number(e.target.value);
      const lbl = document.getElementById("dValBlur");
      if (lbl) lbl.textContent = `${desktopState.glassBlur}px`;
      document.documentElement.style.setProperty("--desktop-glass-blur", `${desktopState.glassBlur}px`);
    });

    document.getElementById("ccNotifBtn")?.addEventListener("click", async () => {
      state.notifEnabled = !state.notifEnabled;
      safeSetStorage(STORAGE_KEYS.NOTIF_ENABLED, String(state.notifEnabled));
      if (state.notifEnabled && "Notification" in window && Notification.permission !== "granted") {
        await Notification.requestPermission().catch(() => {});
      }
      applyThemeAndLanguage();
      checkPermissionsStatus();
    });

    document.getElementById("ccDailyWisdomBtn")?.addEventListener("click", async () => {
      state.dailyWisdom = !state.dailyWisdom;
      safeSetStorage(STORAGE_KEYS.DAILY_WISDOM, String(state.dailyWisdom));
      if (state.dailyWisdom && "Notification" in window && Notification.permission !== "granted") {
        await Notification.requestPermission().catch(() => {});
      }
      applyThemeAndLanguage();
      checkPermissionsStatus();
    });

    document.getElementById("ccTestNotifBtn")?.addEventListener("click", async () => {
      if ("Notification" in window && Notification.permission !== "granted") {
        await Notification.requestPermission().catch(() => {});
        checkPermissionsStatus();
      }
      const pool = state.lang === "ar" ? WISDOMS_AR : WISDOMS_EN;
      const sample = pool[Math.floor(Math.random() * pool.length)];
      dispatchWebNotification("👑 Ask Ramses", sample);
    });

    document.getElementById("ccGrantPermsBtn")?.addEventListener("click", async () => {
      await requestAllWebPermissions();
      renderAndroidControlCenter();
    });
  }

  window.__refreshDesktopDrawer = () => {
    renderAndroidControlCenter();
  };

  // Render initial Android Control Center markup right away (ready for Mobile & Desktop expand)
  renderAndroidControlCenter();

  ccExpandToggleBtn?.addEventListener("click", (e) => {
    e.stopPropagation();
    toggleControlCenter();
  });

  desktopControlCenter?.addEventListener("click", (e) => {
    if (window.innerWidth >= 960 && !desktopWorkspace?.classList.contains("sidebar-expanded") && !e.target.closest("[data-cc-rail]") && !e.target.closest("#ccExpandToggleBtn")) {
      openControlCenter();
    }
  });

  ccRailBtns.forEach((btn) => {
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      const action = btn.getAttribute("data-cc-rail");
      ccRailBtns.forEach((w) => w.classList.remove("active"));
      btn.classList.add("active");

      const isAr = state.lang === "ar";
      switch (action) {
        case "expand":
          openControlCenter();
          break;
        case "newChat":
          createNewSession(true);
          break;
        case "history":
          openHistoryArchiveModal();
          break;
        case "persona":
          state.gem = state.gem === "RAMSES" ? "GEMINI_DEFAULT" : "RAMSES";
          safeSetStorage(STORAGE_KEYS.GEM, state.gem);
          applyThemeAndLanguage();
          showDynamicIsland(state.gem === "RAMSES" ? "👑" : "✦", state.gem === "RAMSES" ? (isAr ? "اسأل رمسيس" : "Ask Ramses") : "Gemini Blue");
          break;
        case "liveCall":
          if (liveCallActive) {
            stopGeminiLiveSession();
            closeAllModals();
          } else {
            openGeminiLiveFullscreen(true);
          }
          break;
        case "3d":
          desktopState.inline3dOpen = true;
          openControlCenter();
          break;
        case "rag":
          openKnowledgeHub();
          break;
        case "quiz":
          openQuizModal();
          break;
        case "theme":
          state.theme = state.theme === "light" ? "dark" : "light";
          safeSetStorage(STORAGE_KEYS.THEME, state.theme);
          applyThemeAndLanguage();
          break;
        case "lang":
          state.lang = state.lang === "ar" ? "en" : "ar";
          safeSetStorage(STORAGE_KEYS.LANG, state.lang);
          applyThemeAndLanguage();
          renderAll();
          checkPermissionsStatus();
          break;
        default:
          openControlCenter();
          break;
      }
    });
  });

  mobileCcTriggerBtn?.addEventListener("click", (e) => {
    e.stopPropagation();
    toggleControlCenter();
  });

  desktopDrawerBackdrop?.addEventListener("click", closeControlCenter);

  document.addEventListener("click", (e) => {
    if (desktopPlusMenu?.classList.contains("open") && !e.target.closest(".plus-container")) {
      desktopPlusMenu.classList.remove("open");
    }
    if (window.innerWidth >= 960 && desktopWorkspace?.classList.contains("sidebar-expanded")) {
      if (!e.target.closest("#desktopControlCenter")) {
        desktopWorkspace.classList.remove("sidebar-expanded");
        ccExpandToggleBtn?.setAttribute("aria-expanded", "false");
      }
    }
  });

  document.getElementById("desktopBrandModelBtn")?.addEventListener("click", () => {
    openModal("modelSelectorModal");
    document.querySelectorAll(".model-option").forEach((el) => {
      el.classList.toggle("selected", el.getAttribute("data-model") === state.model);
    });
  });
  document.getElementById("desktopProfileAuthBtn")?.addEventListener("click", () => openModal("accountApiModal"));
  document.getElementById("desktopFullscreenBtn")?.addEventListener("click", async () => {
    try {
      if (!document.fullscreenElement) await document.documentElement.requestFullscreen();
      else await document.exitFullscreen();
    } catch {}
  });
  document.getElementById("desktopExpandChatBtn")?.addEventListener("click", (e) => {
    desktopState.chatExpanded = !desktopState.chatExpanded;
    e.currentTarget?.setAttribute("aria-expanded", String(desktopState.chatExpanded));
    if (!desktopWorkspace) return;
    if (window.innerWidth < 960) {
      desktopWorkspace.classList.toggle("mobile-chat-expanded", desktopState.chatExpanded);
    } else {
      desktopWorkspace.style.gridTemplateColumns = desktopState.chatExpanded
        ? "var(--desktop-sidebar-width) 0px minmax(0, 1fr)"
        : "";
    }
  });

  document.getElementById("desktopHistoryBannerBtn")?.addEventListener("click", openHistoryArchiveModal);
  document.getElementById("desktopScrollToBottomBtn")?.addEventListener("click", () => scrollChatToBottom(true));
  document.getElementById("desktopChatScroll")?.addEventListener("scroll", () => {
    const scroller = document.getElementById("desktopChatScroll");
    if (!scroller) return;
    const distFromBottom = (scroller.scrollHeight || 0) - (scroller.scrollTop || 0) - (scroller.clientHeight || 0);
    autoFollowWebScroll = distFromBottom <= 56;
    updateScrollToBottomVisibility();
  });

  desktopPlusBtn?.addEventListener("click", (e) => {
    e.stopPropagation();
    desktopPlusMenu?.classList.toggle("open");
  });
  desktopPlusMenu?.querySelectorAll("button").forEach((item) => {
    item.addEventListener("click", () => {
      const action = item.dataset.action;
      desktopPlusMenu.classList.remove("open");
      if (action === "research") {
        state.deepResearchMode = !state.deepResearchMode;
        renderComposerPills();
        desktopMsgInput?.focus();
      } else if (action === "image") {
        document.getElementById("imageFileInput")?.click();
      } else if (action === "book") {
        document.getElementById("bookFileInput")?.click();
      } else if (action === "glb") {
        desktopGlbInput?.click();
      }
    });
  });

  document.getElementById("desktopDeepResearchBtn")?.addEventListener("click", () => {
    state.deepResearchMode = !state.deepResearchMode;
    renderComposerPills();
    desktopMsgInput?.focus();
  });
  document.getElementById("desktopUploadImageBtn")?.addEventListener("click", () => {
    document.getElementById("imageFileInput")?.click();
  });
  document.getElementById("desktopClearImgBtn")?.addEventListener("click", () => {
    state.attachedImageDataUrl = null;
    state.attachedImageMime = null;
    renderComposerPills();
  });
  document.getElementById("desktopMicBtn")?.addEventListener("click", toggleVoiceInput);
  document.getElementById("desktopVoiceWaveBtn")?.addEventListener("click", () => {
    if (liveCallActive) {
      stopGeminiLiveSession();
      closeAllModals();
    } else {
      openGeminiLiveFullscreen(true);
    }
  });
  document.getElementById("desktopEndVoiceHudBtn")?.addEventListener("click", () => {
    stopGeminiLiveSession();
    closeAllModals();
  });

  desktopMsgInput?.addEventListener("keydown", (e) => {
    if ((e.key === "Enter" || e.keyCode === 13) && !e.shiftKey) {
      e.preventDefault();
      sendMessage(desktopMsgInput.value);
    }
  });

  desktopGlbInput?.addEventListener("change", (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const blobUrl = URL.createObjectURL(file);
    const mv = document.getElementById("ramsesModelViewer");
    if (mv) {
      state.gem = "RAMSES";
      safeSetStorage(STORAGE_KEYS.GEM, "RAMSES");
      applyThemeAndLanguage();
      mv.setAttribute("src", blobUrl);
      mv.src = blobUrl;
      showDynamicIsland("🗿", `${file.name} loaded`);
    }
    e.target.value = "";
  });

  let resizeDebounceTimer = null;
  window.addEventListener("resize", () => {
    if (window.innerWidth >= 960) {
      desktopWorkspace?.classList.remove("mobile-cc-open");
      desktopDrawerBackdrop?.classList.remove("open");
      desktopWorkspace?.classList.remove("mobile-chat-expanded");
      mobileCcTriggerBtn?.setAttribute("aria-expanded", "false");
    } else if (desktopWorkspace) {
      desktopWorkspace.classList.remove("sidebar-expanded");
      desktopWorkspace.style.gridTemplateColumns = "";
    }
    if (resizeDebounceTimer) clearTimeout(resizeDebounceTimer);
    resizeDebounceTimer = setTimeout(() => {
      const mv = document.getElementById("ramsesModelViewer");
      if (mv && state.gem === "RAMSES" && !mv.classList.contains("hidden")) {
        ensureModelViewerShadowAlignment(mv);
      }
    }, 180);
  });
  syncModelViewerStageHost();
}

function setAvatarStatus(_label) {
  // Status banner intentionally removed per user design.
}

async function registerServiceWorker() {
  if ("serviceWorker" in navigator && location.protocol.startsWith("http")) {
    try {
      const reg = await navigator.serviceWorker.register("./sw.js");
      if (reg && typeof reg.update === "function") {
        reg.update().catch(() => {});
      }
    } catch {}
  }
}

export const __testHooks = {
  state,
  FIREBASE_CONFIG,
  OAUTH_FIREBASE_CONFIG,
  FIRESTORE_DB_ID,
  deadGeminiModels,
  discoveredModelsByKeySuffix,
  extractGeminiApiKey,
  resolveDirectGeminiModels,
  discoverActiveGeminiModels,
  consumeSseReader,
  streamGeminiResponse,
  syncModelViewerViewport,
  syncModelViewerStageHost,
  ensureModelViewerShadowAlignment,
  setupModelViewerStage,
  enforceLockedNoZoomNoAutoRotate,
  signInWithGoogleWeb
};

if (typeof document !== "undefined") {
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
}
