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

    @Override
    public void start(Stage stage) {
        category.getItems().addAll(Category.values());
        category.setValue(Category.OTHER);
        vpa.textProperty().addListener((o, a, b) -> category.setValue(Categorizer.categorize(b)));
        log.setEditable(false); log.setPrefRowCount(8);
        hour.setEditable(true);

        TabPane tabs = new TabPane(tab("Pay", payPane()), tab("Summary", summaryPane()), tab("Settings", settingsPane()), tab("Demo scenarios", demoPane()));
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> refresh());
        stage.setScene(new Scene(tabs, 640, 560));
        stage.setTitle("Adaptive Payment Friction - prototype (simulated, no real payments)");
        stage.show();
        refresh();
    }

    private static Tab tab(String t, javafx.scene.Node n) { Tab x = new Tab(t, n); x.setClosable(false); return x; }

    private Pane payPane() {
        GridPane g = new GridPane(); g.setHgap(10); g.setVgap(10); g.setPadding(new Insets(16));
        int r = 0;
        g.addRow(r++, new Label("Payee VPA"), vpa);
        g.addRow(r++, new Label("Amount (INR)"), amount);
        g.addRow(r++, new Label("Category"), category);
        g.addRow(r++, new Label("Simulated hour (0-23)"), hour);
        Button pay = new Button("Pay"); pay.setDefaultButton(true); pay.setOnAction(e -> onPay());
        g.addRow(r++, new Label(), pay);
        sms.setPromptText("Paste a UPI SMS, e.g. Rs.450 debited ... to VPA swiggy@icici");
        Button parse = new Button("Fill from SMS"); parse.setOnAction(e -> fromSms());
        g.addRow(r++, new Label("Or parse SMS"), sms);
        g.addRow(r++, new Label(), parse);
        g.add(status, 0, r++, 2, 1);
        g.add(log, 0, r, 2, 1);
        vpa.setPrefWidth(380);
        return g;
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
        var ctx = new PaymentContext(amt, cat, h, ledger.recentCount(now), ledger.spentPeriod(now), ledger.budget, ledger.isEssential(cat));
        Decision d = RiskScorer.decide(ctx);
        boolean proceed = showFriction(d, amt);
        ledger.entries.add(new Ledger.Entry(now, vpa.getText(), cat, amt, d.level(), proceed, d.explain()));
        if (!ledger.isEssential(cat)) bandit.update(RiskScorer.bucket(d.score()), d.level(),
                FrictionBandit.reward(d.level(), !proceed, false, amt, ledger.budget));
        log.appendText((proceed ? "PAID      " : "CANCELLED ") + "INR " + amt + " -> " + vpa.getText() + "\n  why: " + d.explain() + "\n");
        status.setText(proceed ? "Payment simulated." : "Payment cancelled - nothing was spent.");
        refresh();
    }

    /** Shows the prompt for the decision's level; returns true if the user goes ahead. */
    private boolean showFriction(Decision d, double amt) {
        if (d.level() == FrictionLevel.NONE) return true;
        Dialog<Boolean> dlg = new Dialog<>();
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
        VBox b = new VBox(12, summary); b.setPadding(new Insets(16));
        summary.setStyle("-fx-font-size: 16px;");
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

    private Pane demoPane() {
        Button late = new Button("1. Late-night food order"), rent = new Button("2. Essential rent payment"), rep = new Button("3. Repeated small buys");
        late.setOnAction(e -> scenario(0)); rent.setOnAction(e -> scenario(1)); rep.setOnAction(e -> scenario(2));
        Label help = new Label("Each button resets the ledger, preloads history and fills the Pay tab. Go to Pay and press Pay.");
        help.setWrapText(true);
        VBox b = new VBox(12, help, late, rent, rep); b.setPadding(new Insets(16));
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
        status.setText("Scenario loaded. Press Pay.");
        refresh();
    }

    private void fill(String v, String a, int h) { vpa.setText(v); amount.setText(a); hour.getValueFactory().setValue(h); }

    private void refresh() {
        LocalDateTime now = LocalDate.now().atTime(23, 59);
        summary.setText(String.format("Spent today:   INR %.0f%nSpent (7 days): INR %.0f%nBudget (30 days): INR %.0f%nBudget left:   INR %.0f",
                ledger.spentToday(now), ledger.spentWeek(now), ledger.budget, ledger.budgetLeft(now)));
    }

    public static void main(String[] args) { launch(args); }
}
