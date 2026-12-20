(function () {
  "use strict";

  // Set your GitHub "owner/repo" slug here once pushed so all direct APK/AAB links resolve automatically.
  const DEFAULT_GITHUB_REPO = "YOUR_GITHUB_USER/dtra-quantum";
  const RELEASE_TAG = "v35.0";
  const STORAGE_KEY = "dtra_quantum_github_repo";

  function sanitizeRepo(raw) {
    const cleaned = (raw || "")
      .trim()
      .replace(/^https?:\/\/github\.com\//i, "")
      .replace(/\.git$/i, "")
      .replace(/^\/+|\/+$/g, "");
    return /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(cleaned) ? cleaned : null;
  }

  function resolveRepo() {
    const params = new URLSearchParams(window.location.search);
    const fromQuery = sanitizeRepo(params.get("repo"));
    if (fromQuery) {
      try {
        localStorage.setItem(STORAGE_KEY, fromQuery);
      } catch (_) {}
      return fromQuery;
    }
    try {
      const fromStorage = sanitizeRepo(localStorage.getItem(STORAGE_KEY));
      if (fromStorage) return fromStorage;
    } catch (_) {}
    return DEFAULT_GITHUB_REPO;
  }

  function applyRepoLinks(repoSlug) {
    const isPlaceholder = repoSlug === DEFAULT_GITHUB_REPO || !repoSlug;
    const base = `https://github.com/${repoSlug}`;
    const releasesUrl = `${base}/releases`;
    const latestDownload = `${base}/releases/latest/download`;
    const apkUrl = `${latestDownload}/DTRA-Quantum-${RELEASE_TAG}-release.apk`;
    const aabUrl = `${latestDownload}/DTRA-Quantum-${RELEASE_TAG}-release.aab`;
    const shaUrl = `${latestDownload}/SHA256SUMS.txt`;
    const cloneUrl = `${base}.git`;

    document.querySelectorAll("[data-link-apk]").forEach((el) => {
      el.setAttribute("href", isPlaceholder ? "#install" : apkUrl);
    });
    document.querySelectorAll("[data-link-aab]").forEach((el) => {
      el.setAttribute("href", isPlaceholder ? "#install" : aabUrl);
    });
    document.querySelectorAll("[data-link-sha]").forEach((el) => {
      el.setAttribute("href", isPlaceholder ? "#install" : shaUrl);
    });
    document.querySelectorAll("[data-link-releases]").forEach((el) => {
      el.setAttribute("href", isPlaceholder ? "#install" : releasesUrl);
    });
    document.querySelectorAll("[data-git-clone]").forEach((el) => {
      el.textContent = `git clone ${cloneUrl}\ncd ${repoSlug.split("/")[1] || "dtra-quantum"}\n./build-android.sh release`;
    });

    const hint = document.getElementById("repoStatusNote");
    if (hint) {
      if (isPlaceholder) {
        hint.textContent =
          "Maintainer tip: Enter your GitHub owner/repo (e.g. SafethMinistries/dtra-quantum) to activate direct APK/AAB release URLs, or edit DEFAULT_GITHUB_REPO in netlify-site/app.js.";
      } else {
        hint.textContent = `Active GitHub Release Mirror: github.com/${repoSlug} (${RELEASE_TAG})`;
      }
    }
  }

  function initRepoControl() {
    const input = document.getElementById("githubRepoInput");
    const form = document.getElementById("githubRepoForm");
    const initialRepo = resolveRepo();
    if (input && initialRepo !== DEFAULT_GITHUB_REPO) {
      input.value = initialRepo;
    }
    applyRepoLinks(initialRepo);

    if (form && input) {
      form.addEventListener("submit", (ev) => {
        ev.preventDefault();
        const parsed = sanitizeRepo(input.value);
        if (!parsed) {
          const hint = document.getElementById("repoStatusNote");
          if (hint) {
            hint.textContent = "Invalid format — enter owner/repo (example: SafethMinistries/dtra-quantum).";
          }
          return;
        }
        try {
          localStorage.setItem(STORAGE_KEY, parsed);
        } catch (_) {}
        applyRepoLinks(parsed);
      });
    }
  }

  function initTabGroups() {
    document.querySelectorAll("[data-tab-group]").forEach((group) => {
      const buttons = group.querySelectorAll("[data-tab-target]");
      const panels = group.querySelectorAll("[data-tab-panel]");
      buttons.forEach((btn) => {
        btn.addEventListener("click", () => {
          const target = btn.getAttribute("data-tab-target");
          buttons.forEach((b) => {
            const active = b === btn;
            b.classList.toggle("active", active);
            b.setAttribute("aria-selected", active ? "true" : "false");
          });
          panels.forEach((panel) => {
            panel.classList.toggle("active", panel.getAttribute("data-tab-panel") === target);
          });
        });
      });
    });
  }

  function initCopyButtons() {
    document.querySelectorAll("[data-copy-target], [data-copy-text]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        let text = btn.getAttribute("data-copy-text") || "";
        const targetId = btn.getAttribute("data-copy-target");
        if (!text && targetId) {
          const node = document.getElementById(targetId);
          text = node ? node.textContent.trim() : "";
        }
        if (!text) return;

        const original = btn.textContent;
        try {
          await navigator.clipboard.writeText(text);
          btn.textContent = "Copied!";
        } catch (_) {
          btn.textContent = "Select & Copy";
        }
        setTimeout(() => {
          btn.textContent = original;
        }, 1600);
      });
    });
  }

  async function initLivePriceOracle() {
    const pre = document.getElementById("oracleJsonPreview");
    const urlLabel = document.getElementById("netlifyOracleEndpoint");
    const origin = window.location.origin && window.location.origin.startsWith("http")
      ? window.location.origin
      : "https://your-site.netlify.app";
    const endpoint = `${origin}/api/v1/prices`;
    if (urlLabel) {
      urlLabel.textContent = endpoint;
      const copyBtn = document.getElementById("copyOracleUrlBtn");
      if (copyBtn) copyBtn.setAttribute("data-copy-text", endpoint);
    }

    try {
      const res = await fetch("api/v1/prices.json", { cache: "no-store" });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const payload = await res.json();
      if (payload.prices) {
        const setPrice = (id, val) => {
          const el = document.getElementById(id);
          if (el && typeof val === "number") {
            el.textContent = `$${val.toFixed(2)}`;
          }
        };
        setPrice("priceSafeth", payload.prices.SAFETH);
        setPrice("priceSft", payload.prices.SFT);
        setPrice("priceDtra", payload.prices.DTRA);
      }
      if (pre) {
        pre.textContent = JSON.stringify(payload, null, 2);
      }
    } catch (_) {
      // Fallback inline snapshot when opened directly via file:// without HTTP server
      if (pre && !pre.textContent.trim()) {
        pre.textContent = JSON.stringify(
          {
            schema: "dtra-price-oracle-v1",
            network: "dtra-pqc-p2p-mainnet-v1",
            baseCurrency: "USD",
            prices: { SAFETH: 0.1, SFT: 1.0, DTRA: 10.0 }
          },
          null,
          2
        );
      }
    }
  }

  document.addEventListener("DOMContentLoaded", () => {
    initRepoControl();
    initTabGroups();
    initCopyButtons();
    initLivePriceOracle();
  });
})();
