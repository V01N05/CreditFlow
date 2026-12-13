// CreditFlow — small progressive enhancements (the app works without JS).
(function () {
  const $ = (id) => document.getElementById(id);
  const num = (id) => {
    const el = $(id);
    if (!el) return NaN;
    const v = parseFloat(String(el.value).replace(/[,$]/g, ""));
    return Number.isFinite(v) ? v : NaN;
  };
  const pct = (x) => (x * 100).toFixed(1) + "%";

  // Live derived ratios (same formulas as UserData.calculateDerivedRatios).
  function updateRatios() {
    const income = num("annual_income");
    const debt = num("current_debt");
    const req = num("loan_amount");
    const set = (id, value, warnAbove) => {
      const el = $(id);
      if (!el) return;
      if (!Number.isFinite(value)) { el.textContent = "—"; el.classList.remove("warn"); return; }
      el.textContent = pct(value);
      el.classList.toggle("warn", value > warnAbove);
    };
    const ok = income > 0;
    set("r-dti", ok ? debt / income : NaN, 0.36);
    set("r-lti", ok ? req / income : NaN, 1.0);
    set("r-pti", ok ? req / 3 / income : NaN, 0.30);
  }

  const form = $("apply-form");
  if (form) {
    form.addEventListener("input", updateRatios);
    updateRatios();
    form.addEventListener("submit", () => {
      const btn = $("submit-btn");
      if (btn) { btn.classList.add("loading"); btn.querySelector(".btn-label").textContent = "Checking…"; }
    });
    const firstError = form.querySelector(".has-error input, .has-error select");
    if (firstError) firstError.focus();
  }

  // Count-up animation for the credit limit.
  const amount = document.querySelector("[data-countup]");
  if (amount && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    const target = parseInt(amount.dataset.countup, 10);
    const fmt = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD", maximumFractionDigits: 0 });
    const start = performance.now();
    const dur = 900;
    const tick = (t) => {
      const k = Math.min(1, (t - start) / dur);
      const eased = 1 - Math.pow(1 - k, 3);
      amount.textContent = fmt.format(Math.round((target * eased) / 100) * 100);
      if (k < 1) requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
  }
})();
