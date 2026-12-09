public class Customer {
    private int customerId;
    private String customerName;
    private String phone;
    private String address;

    public Customer(int id, String name, String phone, String address) {
        this.customerId = id;
        this.customerName = name;
        this.phone = phone;
        this.address = address;
    }

    public int getCustomerId() { return customerId; }
    public String getCustomerName() { return customerName; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
}
