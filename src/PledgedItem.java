import java.math.BigDecimal;
import java.time.LocalDate;

public class PledgedItem {
    private int itemId;
    private int customerId;
    private String itemType;
    private String description;
    private BigDecimal weight;
    private BigDecimal loanAmount;
    private LocalDate pledgeDate;
    private LocalDate dueDate;
    private Integer goldPurity;
    private BigDecimal goldRatePerGram;
    private BigDecimal estimatedGoldValue;
    private String status;

    public PledgedItem(int id, int cid, String type, String description,
                       BigDecimal weight, BigDecimal loan, LocalDate date) {
        this(id, cid, type, description, weight, loan, date, null, null, null, null, "PLEDGED");
    }

    public PledgedItem(int id, int cid, String type, String description,
                       BigDecimal weight, BigDecimal loan, LocalDate date,
                       LocalDate dueDate) {
        this(id, cid, type, description, weight, loan, date, dueDate, null, null, null, "PLEDGED");
    }

    public PledgedItem(int id, int cid, String type, String description,
                       BigDecimal weight, BigDecimal loan, LocalDate date,
                       LocalDate dueDate, Integer goldPurity,
                       BigDecimal goldRatePerGram, BigDecimal estimatedGoldValue,
                       String status) {
        this.itemId = id;
        this.customerId = cid;
        this.itemType = type;
        this.description = description;
        this.weight = weight;
        this.loanAmount = loan;
        this.pledgeDate = date;
        this.dueDate = dueDate;
        this.goldPurity = goldPurity;
        this.goldRatePerGram = goldRatePerGram;
        this.estimatedGoldValue = estimatedGoldValue;
        this.status = status;
    }

    public int getItemId() { return itemId; }
    public int getCustomerId() { return customerId; }
    public String getItemType() { return itemType; }
    public String getDescription() { return description; }
    public BigDecimal getWeight() { return weight; }
    public BigDecimal getLoanAmount() { return loanAmount; }
    public LocalDate getPledgeDate() { return pledgeDate; }
    public LocalDate getDueDate() { return dueDate; }
    public Integer getGoldPurity() { return goldPurity; }
    public BigDecimal getGoldRatePerGram() { return goldRatePerGram; }
    public BigDecimal getEstimatedGoldValue() { return estimatedGoldValue; }
    public String getStatus() { return status; }
}
