package com.heroes.gpt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** FinRobot deterministic financial calculators. No fabricated market data. */
final class OmegaFinance {
    private OmegaFinance() { }

    static String dcf(JSONObject a) throws Exception {
        double cf = OmegaSupport.number(a, "cash_flow");
        double growth = OmegaSupport.number(a, "growth") / 100.0;
        double discount = OmegaSupport.number(a, "discount") / 100.0;
        double terminal = OmegaSupport.number(a, "terminal_growth") / 100.0;
        int years = Math.max(1, Math.min(30, OmegaSupport.integer(a, "years", 5)));
        double netDebt = OmegaSupport.number(a, "net_debt", 0);
        double shares = OmegaSupport.number(a, "shares", 0);
        if (discount <= terminal) throw new Exception("Discount rate must exceed terminal growth.");
        JSONArray flows = new JSONArray();
        double pv = 0, current = cf;
        for (int y = 1; y <= years; y++) {
            current *= 1 + growth;
            double discounted = current / Math.pow(1 + discount, y);
            pv += discounted;
            flows.put(new JSONObject().put("year", y).put("cash_flow", OmegaSupport.round(current))
                    .put("present_value", OmegaSupport.round(discounted)));
        }
        double terminalValue = current * (1 + terminal) / (discount - terminal);
        double terminalPv = terminalValue / Math.pow(1 + discount, years);
        double enterprise = pv + terminalPv, equity = enterprise - netDebt;
        JSONObject out = new JSONObject().put("assumptions", new JSONObject()
                        .put("cash_flow", cf).put("growth_percent", growth * 100)
                        .put("discount_percent", discount * 100)
                        .put("terminal_growth_percent", terminal * 100).put("years", years))
                .put("projection", flows).put("pv_explicit", OmegaSupport.round(pv))
                .put("terminal_value", OmegaSupport.round(terminalValue))
                .put("pv_terminal", OmegaSupport.round(terminalPv))
                .put("enterprise_value", OmegaSupport.round(enterprise))
                .put("equity_value", OmegaSupport.round(equity))
                .put("disclaimer", "Deterministic arithmetic on user assumptions; not investment advice.");
        if (shares > 0) out.put("value_per_share", OmegaSupport.round(equity / shares));
        return OmegaSupport.pretty(out);
    }

    static String ratios(JSONObject a) throws Exception {
        double price = OmegaSupport.number(a, "price"), eps = OmegaSupport.number(a, "eps");
        double bv = OmegaSupport.number(a, "book_value"), ni = OmegaSupport.number(a, "net_income");
        double equity = OmegaSupport.number(a, "equity"), assets = OmegaSupport.number(a, "assets", 0);
        double liabilities = OmegaSupport.number(a, "liabilities", 0);
        return OmegaSupport.pretty(new JSONObject()
                .put("pe", eps == 0 ? JSONObject.NULL : OmegaSupport.round(price / eps))
                .put("price_to_book", bv == 0 ? JSONObject.NULL : OmegaSupport.round(price / bv))
                .put("roe_percent", equity == 0 ? JSONObject.NULL : OmegaSupport.round(100 * ni / equity))
                .put("roa_percent", assets == 0 ? JSONObject.NULL : OmegaSupport.round(100 * ni / assets))
                .put("debt_to_equity", equity == 0 ? JSONObject.NULL : OmegaSupport.round(liabilities / equity))
                .put("debt_to_assets", assets == 0 ? JSONObject.NULL : OmegaSupport.round(liabilities / assets))
                .put("disclaimer", "Ratios are computed only from the supplied values."));
    }

    static String risk(JSONObject a) throws Exception {
        List<Double> raw = OmegaSupport.numbers(OmegaSupport.required(a, "returns"));
        if (raw.size() < 2) throw new Exception("Provide at least two periodic returns.");
        boolean percent = false;
        for (double d : raw) if (Math.abs(d) > 2) percent = true;
        List<Double> r = new ArrayList<>();
        for (double d : raw) r.add(percent ? d / 100.0 : d);
        double mean = 0;
        for (double d : r) mean += d;
        mean /= r.size();
        double variance = 0, downside = 0;
        for (double d : r) {
            variance += (d - mean) * (d - mean);
            if (d < 0) downside += d * d;
        }
        variance /= Math.max(1, r.size() - 1);
        double vol = Math.sqrt(variance), nav = 1, peak = 1, maxDd = 0;
        for (double d : r) {
            nav *= 1 + d;
            peak = Math.max(peak, nav);
            maxDd = Math.min(maxDd, nav / peak - 1);
        }
        return OmegaSupport.pretty(new JSONObject().put("observations", r.size())
                .put("input_interpreted_as", percent ? "percent" : "decimal")
                .put("mean_period_return", OmegaSupport.round(mean))
                .put("period_volatility", OmegaSupport.round(vol))
                .put("annualized_volatility_252", OmegaSupport.round(vol * Math.sqrt(252)))
                .put("downside_deviation", OmegaSupport.round(Math.sqrt(downside / r.size())))
                .put("max_drawdown_percent", OmegaSupport.round(maxDd * 100))
                .put("sharpe_252_zero_rf", vol == 0 ? JSONObject.NULL : OmegaSupport.round(mean / vol * Math.sqrt(252)))
                .put("ending_nav", OmegaSupport.round(nav))
                .put("disclaimer", "Historical arithmetic only; not a forecast."));
    }

    static String portfolio(JSONObject a) throws Exception {
        String[] rows = OmegaSupport.required(a, "holdings").split("[\\n,;]+");
        JSONArray normalized = new JSONArray();
        double total = 0, weightedReturn = 0, hhi = 0;
        List<JSONObject> temp = new ArrayList<>();
        for (String row : rows) {
            String[] p = row.trim().split(":");
            if (p.length < 2) throw new Exception("Invalid holding: " + row);
            double weight = Double.parseDouble(p[1].trim());
            double ret = p.length > 2 ? Double.parseDouble(p[2].trim()) : 0;
            if (weight < 0) throw new Exception("Negative weight is not supported.");
            temp.add(new JSONObject().put("symbol", p[0].trim()).put("weight", weight).put("return", ret));
            total += weight;
            weightedReturn += weight * ret;
        }
        if (total <= 0) throw new Exception("Total weight must be positive.");
        for (JSONObject h : temp) {
            double w = h.getDouble("weight") / total;
            hhi += w * w;
            normalized.put(new JSONObject().put("symbol", h.optString("symbol"))
                    .put("normalized_weight", OmegaSupport.round(w))
                    .put("return_percent", h.getDouble("return")));
        }
        return OmegaSupport.pretty(new JSONObject().put("holdings", normalized)
                .put("weighted_return_percent", OmegaSupport.round(weightedReturn / total))
                .put("herfindahl_index", OmegaSupport.round(hhi))
                .put("effective_holdings", OmegaSupport.round(1 / hhi))
                .put("input_weight_sum", total)
                .put("note", "Weights normalized to 1. Inputs are not live market quotes."));
    }

    static String report(JSONObject a) throws Exception {
        String ticker = OmegaSupport.required(a, "ticker").toUpperCase(Locale.US);
        String company = OmegaSupport.required(a, "company");
        double growth = OmegaSupport.number(a, "revenue_growth");
        double margin = OmegaSupport.number(a, "operating_margin");
        String thesis = OmegaSupport.required(a, "thesis");
        return "# " + company + " (" + ticker + ") — Research worksheet\n\n"
                + "Generated: " + OmegaSupport.now() + "\n\n"
                + "## User-supplied operating inputs\n"
                + "- Revenue growth: " + growth + "%\n- Operating margin: " + margin + "%\n\n"
                + "## Thesis and source notes\n" + thesis + "\n\n"
                + "## Verification checklist\n"
                + "- [ ] Tie revenue and margin to a primary filing.\n"
                + "- [ ] Run finrobot.dcf with explicit cash-flow assumptions.\n"
                + "- [ ] Run finrobot.ratios with verified per-share inputs.\n"
                + "- [ ] Record downside case and disconfirming evidence.\n\n"
                + "> Not investment advice. No market-data fetch or recommendation is performed.\n";
    }
}