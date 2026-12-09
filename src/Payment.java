
import java.math.BigDecimal;
import java.time.LocalDate;

public class Payment {

    private int customerId;
    private BigDecimal amount;
    private LocalDate date;
    private String type;

    public Payment(int customerId, BigDecimal amount,
                   LocalDate date, String type) {

        this.customerId = customerId;
        this.amount = amount;
        this.date = date;
        this.type = type;
    }

    public int getCustomerId() {
        return customerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getType() {
        return type;
    }
}
