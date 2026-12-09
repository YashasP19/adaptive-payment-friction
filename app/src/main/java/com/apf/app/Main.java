package com.apf.app;

import com.apf.parser.*;
import com.apf.policy.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javafx.animation.*;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import javafx.util.Duration;

/** Demo app: simulated UPI pay screen with risk-based friction. No real payments. */
public class Main extends Application {
    private final Ledger ledger = new Ledger();
    private final FrictionBandit bandit = new FrictionBandit(0.0, 1); // learns from outcomes; rules drive the demo decisions

    private final TextField amount = new TextField(), vpa = new TextField(), sms = new TextField();
    private final ChoiceBox<Category> category = new ChoiceBox<>();
    private final Spinner<Integer> hour = new Spinner<>(0, 23, LocalTime.now().getHour());
    private final TextArea log = new TextArea();
    private final Label summary = new Label(), status = new Label();
    private final TextField budgetField = new TextField();
    private final VBox essentialBoxes = new VBox(6);
    private final Label stepBanner = new Label("Step 1: pick a demo scenario below (or type your own payment), then press Pay.");
    private final Label badge = new Label("-"), riskText = new Label(), reasons = new Label();
    private final ProgressBar riskBar = new ProgressBar(0), budgetBar = new ProgressBar(0);
    private final Label budgetLabel = new Label();

    @Override
    public void start(Stage stage) {
        category.getItems().addAll(Category.values());
        category.setValue(Category.OTHER);
        vpa.textProperty().addListener((o, a, b) -> category.setValue(Categorizer.categorize(b)));
        log.setEditable(false); log.setPrefRowCount(8);
        hour.setEditable(true);

        TabPane tabs = new TabPane(tab("Pay", payPane()), tab("Summary", summaryPane()), tab("Settings", settingsPane()));
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> refresh());
        amount.textProperty().addListener((o, a, b) -> preview());
        category.valueProperty().addListener((o, a, b) -> preview());
        hour.valueProperty().addListener((o, a, b) -> preview());
        Scene scene = new Scene(tabs, 700, 760);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        stage.setScene(scene);
        stage.setTitle("Adaptive Payment Friction - prototype (simulated, no real payments)");
        stage.show();
        refresh();
        preview();
    }

    private static Tab tab(String t, javafx.scene.Node n) { Tab x = new Tab(t, n); x.setClosable(false); return x; }

    private Pane payPane() {
        Label title = new Label("Pay (simulated UPI - no real money)"); title.getStyleClass().add("title");
        stepBanner.getStyleClass().add("step"); stepBanner.setWrapText(true);

        Label demo = new Label("Demo scenarios:"); demo.getStyleClass().add("subtle");
        Button b1 = chip("Late-night food order", 0), b2 = chip("Essential rent", 1), b3 = chip("Repeated small buys", 2);
        HBox chips = new HBox(8, demo, b1, b2, b3);

        GridPane g = new GridPane(); g.setHgap(10); g.setVgap(10);
        g.addRow(0, new Label("Payee VPA"), vpa);
        g.addRow(1, new Label("Amount (INR)"), amount);
        g.addRow(2, new Label("Category"), category);
        g.addRow(3, new Label("Simulated hour"), hour);
        vpa.setPromptText("e.g. swiggy@icici"); amount.setPromptText("e.g. 450");
        vpa.setPrefWidth(360);
        Button pay = new Button("Pay"); pay.getStyleClass().add("pay-btn"); pay.setDefaultButton(true); pay.setOnAction(e -> onPay());
        g.add(pay, 1, 4);
        VBox form = new VBox(10, g); form.getStyleClass().add("card");

        badge.getStyleClass().add("badge");
        Label riskTitle = new Label("Friction preview (updates as you type)"); riskTitle.getStyleClass().add("subtle");
        riskBar.setPrefWidth(300);
        reasons.setWrapText(true);
        VBox card = new VBox(8, riskTitle, new HBox(12, badge, riskText), riskBar, reasons); card.getStyleClass().add("card");

        sms.setPromptText("Paste a UPI SMS, e.g. Rs.450 debited ... to VPA swiggy@icici");
        Button parse = new Button("Fill form from SMS"); parse.setOnAction(e -> fromSms());
        VBox smsBox = new VBox(6, new Label("Parser demo"), sms, parse); smsBox.getStyleClass().add("card");

        status.getStyleClass().add("subtle"); status.setWrapText(true);
        VBox v = new VBox(12, title, stepBanner, chips, form, card, smsBox, status, log);
        v.setPadding(new Insets(16));
        VBox.setVgrow(log, Priority.ALWAYS);
        return v;
    }

    private Button chip(String text, int n) {
        Button b = new Button(text); b.getStyleClass().add("scenario"); b.setOnAction(e -> scenario(n)); return b;
    }

    /** Live friction preview from the current form values. */
    private void preview() {
        double amt;
        try { amt = Double.parseDouble(amount.getText().trim()); } catch (Exception ex) { amt = 0; }
        if (amt <= 0) { setBadge(null); riskText.setText("Enter an amount to see the friction level"); reasons.setText(""); riskBar.setProgress(0); return; }
        Decision d = decide(amt);
        setBadge(d.level());
        riskText.setText("risk " + String.format("%.2f", d.score()));
        riskBar.setProgress(d.score());
        reasons.setText("Why:  " + String.join("  |  ", d.reasons()));
    }

    private void setBadge(FrictionLevel l) {
        badge.getStyleClass().removeIf(c -> c.startsWith("lvl-"));
        if (l == null) { badge.setText("-"); return; }
        badge.setText(l.name());
        badge.getStyleClass().add("lvl-" + l.name().toLowerCase());
    }

    private Decision decide(double amt) {
        int h = hour.getValue() == null ? LocalTime.now().getHour() : hour.getValue();
        LocalDateTime now = LocalDate.now().atTime(h, 0);
        Category cat = category.getValue();
        return RiskScorer.decide(new PaymentContext(amt, cat, h, ledger.recentCount(now), ledger.spentPeriod(now), ledger.budget, ledger.isEssential(cat)));
    }

    private void fromSms() {
        var p = SmsParser.parse(sms.getText());
        if (p.isEmpty() || p.get().direction() != Direction.DEBIT) { status.setText("Could not read a debit from that text."); return; }
        var t = p.get();
        vpa.setText(t.vpa() != null ? t.vpa() : t.merchant());
        amount.setText(String.valueOf(t.amount()));
        category.setValue(t.category());
        status.setText("Parsed: " + t.merchant() + ", INR " + t.amount() + ", " + t.category());
    }

    private void onPay() {
        double amt;
        try { amt = Double.parseDouble(amount.getText().trim()); } catch (Exception ex) { status.setText("Enter a valid amount."); return; }
        if (amt <= 0 || vpa.getText().isBlank()) { status.setText("Enter payee VPA and amount."); return; }
        int h = hour.getValue() == null ? LocalTime.now().getHour() : hour.getValue();
        LocalDateTime now = LocalDate.now().atTime(h, 0);
        Category cat = category.getValue();
        Decision d = decide(amt);
        boolean proceed = showFriction(d, amt);
        ledger.entries.add(new Ledger.Entry(now, vpa.getText(), cat, amt, d.level(), proceed, d.explain()));
        if (!ledger.isEssential(cat)) bandit.update(RiskScorer.bucket(d.score()), d.level(),
                FrictionBandit.reward(d.level(), !proceed, false, amt, ledger.budget));
        log.appendText((proceed ? "PAID      " : "CANCELLED ") + "INR " + amt + " -> " + vpa.getText() + "\n  why: " + d.explain() + "\n");
        status.getStyleClass().removeAll("ok", "bad");
        status.getStyleClass().add(proceed ? "ok" : "bad");
        status.setText(proceed ? "Payment simulated (INR " + amt + ")." : "Cancelled - friction helped: INR " + amt + " not spent.");
        stepBanner.setText("Step 3: open the Summary tab to see today / week / budget left, or load another scenario.");
        refresh(); preview();
    }

    /** Shows the prompt for the decision's level; returns true if the user goes ahead. */
    private boolean showFriction(Decision d, double amt) {
        if (d.level() == FrictionLevel.NONE) return true;
        Dialog<Boolean> dlg = new Dialog<>();
        dlg.getDialogPane().getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        dlg.setTitle("Before you pay");
        ButtonType go = new ButtonType("Pay anyway", ButtonBar.ButtonData.OK_DONE);
        ButtonType stop = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        dlg.getDialogPane().getButtonTypes().addAll(go, stop);
        Button goBtn = (Button) dlg.getDialogPane().lookupButton(go);
        VBox box = new VBox(10); box.setPadding(new Insets(10)); box.setPrefWidth(420);
        Label why = new Label("Why you're seeing this (" + d.level() + ", risk " + String.format("%.2f", d.score()) + "):\n - " + String.join("\n - ", d.reasons()));
        why.setWrapText(true);
        switch (d.level()) {
            case NUDGE -> box.getChildren().addAll(new Label("Quick check: INR " + amt + ". Still want to pay?"), why);
            case PAUSE -> {
                Label cd = new Label("Take a breath... 5");
                goBtn.setDisable(true);
                int[] left = {5};
                Timeline t = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
                    left[0]--;
                    if (left[0] <= 0) { cd.setText("You can continue now."); goBtn.setDisable(false); }
                    else cd.setText("Take a breath... " + left[0]);
                }));
                t.setCycleCount(5); t.play();
                dlg.setOnHidden(e -> t.stop());
                box.getChildren().addAll(cd, why);
            }
            default -> { // REFLECT
                ToggleGroup tg = new ToggleGroup();
                RadioButton planned = new RadioButton("Yes, I planned this / I need it");
                RadioButton impulse = new RadioButton("No, it's more of an impulse");
                planned.setToggleGroup(tg); impulse.setToggleGroup(tg);
                goBtn.setDisable(true);
                tg.selectedToggleProperty().addListener((o, a, b) -> goBtn.setDisable(b == null));
                box.getChildren().addAll(new Label("Reflect: was this payment of INR " + amt + " planned?"), planned, impulse, why);
            }
        }
        dlg.getDialogPane().setContent(box);
        dlg.setResultConverter(bt -> bt == go);
        return dlg.showAndWait().orElse(false);
    }

    private Pane summaryPane() {
        Label t = new Label("Spending summary"); t.getStyleClass().add("title");
        summary.setStyle("-fx-font-size: 16px;");
        budgetBar.setPrefWidth(400);
        VBox card = new VBox(10, summary, budgetLabel, budgetBar); card.getStyleClass().add("card");
        VBox b = new VBox(12, t, card); b.setPadding(new Insets(16));
        return b;
    }

    private Pane settingsPane() {
        budgetField.setText(String.valueOf((int) ledger.budget));
        Button save = new Button("Save"); 
        save.setOnAction(e -> { try { ledger.budget = Double.parseDouble(budgetField.getText()); refresh(); } catch (Exception ex) { /* ignore bad input */ } });
        for (Category c : Category.values()) {
            CheckBox cb = new CheckBox(c.name()); cb.setSelected(ledger.isEssential(c));
            cb.selectedProperty().addListener((o, a, on) -> { if (on) ledger.essentials.add(c); else ledger.essentials.remove(c); });
            essentialBoxes.getChildren().add(cb);
        }
        VBox b = new VBox(10, new Label("Monthly discretionary budget (INR)"), budgetField, save,
                new Label("Essential categories (zero friction, not counted against budget):"), essentialBoxes);
        b.setPadding(new Insets(16));
        return b;
    }

    private void seed(int hoursAgoH, int hr, String v, Category c, double a) {
        ledger.entries.add(new Ledger.Entry(LocalDate.now().atTime(hr, 0), v, c, a, FrictionLevel.NONE, true, "seeded history"));
    }

    private void scenario(int n) {
        ledger.entries.clear(); log.clear();
        ledger.budget = 6000; budgetField.setText("6000");
        LocalDateTime base = LocalDate.now().minusDays(10).atTime(12, 0);
        switch (n) {
            case 0 -> { // late-night food: 2 orders earlier tonight, mid-month spend
                ledger.entries.add(new Ledger.Entry(base, "shopping-history@x", Category.SHOPPING, 3800, FrictionLevel.NONE, true, "seeded"));
                seed(0, 22, "swiggy@icici", Category.FOOD, 320); seed(0, 22, "zomato@hdfcbank", Category.FOOD, 280);
                fill("swiggy@icici", "650", 23);
            }
            case 1 -> { // essential rent
                ledger.entries.add(new Ledger.Entry(base, "shopping-history@x", Category.SHOPPING, 5900, FrictionLevel.NONE, true, "seeded"));
                fill("landlord@okaxis", "7500", 10);
            }
            default -> { // repeated small buys
                ledger.entries.add(new Ledger.Entry(base, "shopping-history@x", Category.SHOPPING, 5000, FrictionLevel.NONE, true, "seeded"));
                for (int i = 0; i < 4; i++) seed(0, 10 + i, "meesho@ybl", Category.SHOPPING, 99);
                fill("meesho@ybl", "199", 15);
            }
        }
        status.setText("");
        stepBanner.setText("Step 2: check the friction preview below, then press Pay to see the prompt.");
        refresh();
    }

    private void fill(String v, String a, int h) { vpa.setText(v); amount.setText(a); hour.getValueFactory().setValue(h); }

    private void refresh() {
        LocalDateTime now = LocalDate.now().atTime(23, 59);
        summary.setText(String.format("Spent today:   INR %.0f%nSpent (7 days): INR %.0f%nBudget (30 days): INR %.0f%nBudget left:   INR %.0f",
                ledger.spentToday(now), ledger.spentWeek(now), ledger.budget, ledger.budgetLeft(now)));
        double used = ledger.spentPeriod(now) / ledger.budget;
        budgetBar.setProgress(Math.min(1, used));
        budgetBar.getStyleClass().remove("over");
        if (used > 1) budgetBar.getStyleClass().add("over");
        budgetLabel.setText(String.format("%.0f%% of budget used", used * 100));
    }

    public static void main(String[] args) { launch(args); }
}
