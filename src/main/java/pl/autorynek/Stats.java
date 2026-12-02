package pl.autorynek;

/** Statystyki sesji. */
public class Stats {
    public double startBalance = -1;
    public long startMs = System.currentTimeMillis();
    public int boughtItems, buyActions, soldActions, listedActions;
    public double spent, soldValue, listedValue, estProfit;

    public void reset(double bal) {
        startBalance = bal;
        startMs = System.currentTimeMillis();
        boughtItems = buyActions = soldActions = listedActions = 0;
        spent = soldValue = listedValue = estProfit = 0;
    }

    public void bought(int qty, double paid, double est) {
        boughtItems += qty;
        buyActions++;
        spent += paid;
        if (!Double.isNaN(est)) estProfit += est;
    }

    public void listed(double value) {
        listedActions++;
        listedValue += value;
    }

    public void sold(double value) {
        soldActions++;
        if (value > 0) {
            soldValue += value;
            listedValue = Math.max(0, listedValue - value);
        }
    }

    public String time() {
        long s = (System.currentTimeMillis() - startMs) / 1000;
        return String.format("%dh %02dm", s / 3600, (s % 3600) / 60);
    }
}
