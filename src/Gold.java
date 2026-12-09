
import java.util.Scanner;

public class Gold {

    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);

        System.out.println("================================");
        System.out.println("   NEZU GOLD VALUE INTELLIGENCE");
        System.out.println("================================");

        System.out.print("Enter Gold Weight (grams): ");
        double weight = sc.nextDouble();

        System.out.print("Enter Gold Purity (18, 22, 24): ");
        int purity = sc.nextInt();

        System.out.print("Enter 24K Gold Rate per gram: ");
        double rate = sc.nextDouble();

        System.out.print("Enter Loan Amount: ");
        double loan = sc.nextDouble();

        if (weight <= 0 || rate <= 0 || loan < 0 ||
            (purity != 18 && purity != 22 && purity != 24)) {
            System.out.println("Invalid input!");
            sc.close();
            return;
        }

        double goldValue = weight * rate * purity / 24;
        double ltv = (loan / goldValue) * 100;

        System.out.println("\n======= NEZU VALUATION =======");
        System.out.printf("Gold Value: Rs. %.2f%n", goldValue);
        System.out.printf("Loan Amount: Rs. %.2f%n", loan);
        System.out.printf("Loan-to-Value: %.2f%%%n", ltv);

        System.out.println("==============================");

        sc.close();
    }
}
