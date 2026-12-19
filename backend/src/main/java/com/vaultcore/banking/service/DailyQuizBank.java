package com.vaultcore.banking.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class DailyQuizBank {

    private static final List<QuizQuestion> QUESTIONS = List.of(
            new QuizQuestion(
                    "q1",
                    "Which habit best protects you against unexpected expenses?",
                    List.of("Keeping an emergency fund", "Spending salary before bills",
                            "Ignoring small recurring charges", "Borrowing for everyday purchases"),
                    0,
                    "An emergency fund gives you a cash buffer for urgent, unplanned costs so you do not rely on high-interest debt."),
            new QuizQuestion(
                    "q2",
                    "What does a monthly budget mainly help you do?",
                    List.of("Guarantee investment returns", "Track income and plan spending",
                            "Increase credit card interest", "Avoid paying taxes"),
                    1,
                    "A budget compares expected income with planned spending so you can direct money toward needs, goals and savings."),
            new QuizQuestion(
                    "q3",
                    "If you save $100 each month, how much have you saved after one year?",
                    List.of("$1,000", "$1,200", "$1,500", "$2,400"),
                    1,
                    "Saving $100 for 12 months gives $100 x 12 = $1,200, before any interest."),
            new QuizQuestion(
                    "q4",
                    "What is compound interest?",
                    List.of("Interest only on the original amount", "Interest earned on both principal and previous interest",
                            "A one-time bank fee", "A type of paycheck deduction"),
                    1,
                    "Compounding means your interest can earn interest too, helping savings grow faster over time."),
            new QuizQuestion(
                    "q5",
                    "Which debt is usually the smartest to pay off first when money is tight?",
                    List.of("A loan with 0% interest", "A debt you can ignore",
                            "A loan with the highest interest rate", "The smallest balance regardless of rate"),
                    2,
                    "Paying the highest-interest debt first usually reduces the total interest cost fastest."),
            new QuizQuestion(
                    "q6",
                    "What is the main purpose of an emergency fund?",
                    List.of("To pay for unexpected essential expenses", "To buy luxury items on sale",
                            "To replace long-term retirement savings", "To cover routine monthly groceries"),
                    0,
                    "An emergency fund is reserved for unexpected essentials such as medical bills or urgent home repairs."),
            new QuizQuestion(
                    "q7",
                    "Which action can improve your credit score over time?",
                    List.of("Paying bills on time and keeping credit use low", "Closing every credit card immediately",
                            "Missing payments by a few days", "Taking on many new loans at once"),
                    0,
                    "On-time payments and low credit utilization are among the strongest positive credit-score factors."),
            new QuizQuestion(
                    "q8",
                    "What does diversifying investments mean?",
                    List.of("Putting all money in one stock", "Avoiding savings accounts",
                            "Guaranteeing a profit", "Spreading money across different assets"),
                    3,
                    "Diversification spreads money across assets so a single poor performer does not dominate your results."),
            new QuizQuestion(
                    "q9",
                    "If inflation rises, what happens to the purchasing power of cash kept idle?",
                    List.of("It increases", "It decreases", "It stays exactly the same", "It doubles"),
                    1,
                    "Inflation raises prices, so the same amount of idle cash buys fewer goods and services over time."),
            new QuizQuestion(
                    "q10",
                    "What is a sinking fund?",
                    List.of("Money set aside gradually for a planned future expense", "A bank account with no withdrawals allowed",
                            "A tax refund from the government", "A type of high-risk investment"),
                    0,
                    "A sinking fund breaks a known future expense into manageable monthly savings, such as car insurance or a holiday."),
            new QuizQuestion(
                    "q11",
                    "Which is a need rather than a want in a budget?",
                    List.of("Latest streaming upgrade", "Rent and utilities", "Designer sneakers", "Extra dining-out treats"),
                    1,
                    "Rent and utilities are essential living costs; the other examples are discretionary wants."),
            new QuizQuestion(
                    "q12",
                    "What is a healthy first step before making a large purchase?",
                    List.of("Compare it with your budget and savings goals", "Borrow the full amount immediately",
                            "Skip checking the price", "Cancel your emergency fund"),
                    0,
                    "Checking the purchase against your budget and goals helps you avoid impulsive spending and unnecessary debt.")
    );

    public QuizQuestion getDailyQuestion(LocalDate date) {
        int index = (int) Math.floorMod(date.toEpochDay(), (long) QUESTIONS.size());
        return QUESTIONS.get(index);
    }

    public record QuizQuestion(
            String id,
            String prompt,
            List<String> options,
            int correctOptionIndex,
            String explanation
    ) {
    }
}
