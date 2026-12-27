package cvapps.expense

import cvapps.expense.pay.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The wordings banks and payment apps use, with made-up names and numbers. A new wording that isn't understood belongs here first. */
class ReaderTest {
    private fun sms(text: String, want: String) = assertEquals(text, want, Reader.read(text, Via.SMS)?.toString())
    private fun mail(text: String, want: String) = assertEquals(text, want, Reader.read(text, Via.MAIL)?.toString())
    private fun app(title: String, text: String, want: String?) = assertEquals("$title / $text", want, Reader.read(text, Via.APP, title)?.toString())
    private fun none(text: String) { assertNull(text, Reader.read(text, Via.SMS)?.toString()); assertNull(text, Reader.read(text, Via.APP)?.toString()) }

    @Test fun hdfc() {
        sms("Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY LIMITED\nOn 26/12/26\nRef 636012345678\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808", "250.0|Swiggy||636012345678|UPI")
        sms("Sent Rs.20.00 From HDFC Bank A/C x1234 To Mr RAMESH KUMAR PATEL On 26/12/26 Ref 636012345679 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808", "20.0|Ramesh Kumar Patel||636012345679|UPI")
        sms("Amt Sent Rs.1,120.50\nFrom HDFC Bank A/C *1234\nTo SHREE GANESH MEDICAL STORE\nOn 08-10\nRef 428012345678\nNot You? Call 18002586161/SMS BLOCK UPI to 7308080808", "1120.5|Shree Ganesh Medical Store||428012345678|UPI")
        sms("HDFC Bank: Rs 45.00 debited from a/c **1234 on 12-10-26 to VPA paytmqr281005050101@paytm(UPI Ref No 228512345678). Not you? Call on 18002586161 to report", "45.0||paytmqr281005050101@paytm|228512345678|UPI")
        sms("Rs.500.00 debited from a/c **1234 on 05-06-26 to a/c **9876 (UPI Ref No. 315612345678). Not you? Call on 18002586161 to report", "500.0|||315612345678|UPI")
        sms("UPI Mandate: Sent Rs.199.00 from HDFC Bank A/c 1234 To Netflix 05/11/26 Ref 530912345678 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808", "199.0|Netflix||530912345678|UPI")
        sms("Rs.899.00 sent from HDFC Bank RuPay Credit Card XX1234 to zepto@ybl on 26-12-26 (UPI Ref No 636099999999)", "899.0|Zepto|zepto@ybl|636099999999|UPI")
        sms("Spent Rs.1200 On HDFC Bank Card 1234 At AMAZON PAY INDIA On 2026-10-03:19:26:35. Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 1234 to 7308080808", "1200.0|Amazon Pay|||CARD")
        sms("Alert: You've spent Rs.799.00 On HDFC Bank CREDIT Card xx1234 At CAFE BLUE On 2026-11-02:11:20:30 Avl bal: Rs.45,000.00", "799.0|Cafe Blue|||CARD")
        mail("❗ You have done a UPI txn. Check details!\nDear Customer, Rs.38.00 has been debited from account 1234 to VPA raju.tea@ybl RAJU TEA STALL on 26-12-26. Your UPI transaction reference number is 636011112222. If you did not authorize this transaction, please report it", "38.0|Raju Tea Stall|raju.tea@ybl|636011112222|UPI")
        mail("Dear Customer, Rs.310.00 is debited from your account ending 1234 towards VPA zomato@hdfcbank (ZOMATO LIMITED) on 26-12-26. UPI transaction reference no.: 636033334444.", "310.0|Zomato|zomato@hdfcbank|636033334444|UPI")
    }

    @Test fun sbi() {
        sms("Dear UPI user A/C X1234 debited by 250.0 on date 26Dec26 trf to SWIGGY Refno 636012345678. If not u? call 1800111109. -SBI", "250.0|Swiggy||636012345678|UPI")
        sms("Dear UPI user A/C X1234 debited by 60 on date 26Dec26 trf to KISHAN KIRANA STOR Refno 636012345670 If not u? call-1800111109 for other services-18001234-SBI", "60.0|Kishan Kirana Stor||636012345670|UPI")
        sms("Dear SBI UPI User, ur A/cX1234 debited by Rs250 on 26Dec26 transfer to ASHA M PATEL Ref No 636012345671. If not done by u, fwd this SMS to 7400165218/Call 1800111109 or 09449112211 to block UPI -SBI", "250.0|Asha M Patel||636012345671|UPI")
        sms("Rs.1,200.00 spent on your SBI Credit Card ending 1234 at DECATHLON SPORTS on 26/12/26. Trxn. not done by you? Report at https://sbicard.com/Dispute", "1200.0|Decathlon|||CARD")
        sms("Dear SBI UPI User, ur A/cX1234 credited by Rs250 on 26Dec26 against reversal of txn (Ref no 636012345678)", "250.0|||636012345678|UPI|back")
    }

    @Test fun icici() {
        sms("ICICI Bank Acct XX123 debited for Rs 250.00 on 26-Dec-26; SWIGGY credited. UPI:636012345678. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.", "250.0|Swiggy||636012345678|UPI")
        sms("ICICI Bank Acct XX123 debited for Rs 1,05,000.00 on 26-Dec-26; Asha Patel credited. UPI:636012345677. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.", "105000.0|Asha Patel||636012345677|UPI")
        sms("INR 799.00 spent using ICICI Bank Card XX1234 on 26-Dec-26 on AMAZON PAY IN G. Avl Limit: INR 1,00,000.00. If not you, call 1800 2662/SMS BLOCK 1234 to 9215676766.", "799.0|Amazon Pay|||CARD")
        sms("Sent Rs.75.00 From ICICI Bank A/C *1234 To HOTEL GREEN VIEW On 26/12/26 Ref 636012345600. Not You? Call 18002662/SMS BLOCK UPI to 5676766", "75.0|Hotel Green View||636012345600|UPI")
    }

    @Test fun axis() {
        sms("INR 250.00 debited\nA/c no. XX1234\n26-12-26, 19:26:35\nUPI/P2M/636012345678/SWIGGY\nNot you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank", "250.0|Swiggy||636012345678|UPI")
        sms("INR 40.00 debited from A/c no. XX1234 on 26-12-26 19:26:35 IST UPI/P2A/636012345611/RAKESH SHAH Not you? SMS BLOCKUPI Cust ID to 919951860002 Axis Bank", "40.0|Rakesh Shah||636012345611|UPI")
        sms("Spent INR 799\nAxis Bank Card no. XX1234\n26-12-26 19:26:35 IST\nBLINKIT\nAvl Limit: INR 100000.55\nNot you? SMS BLOCK 1234 to 919951860002", "799.0|Blinkit|||CARD")
    }

    @Test fun otherBanks() {
        sms("Sent Rs.90.00 from Kotak Bank AC X1234 to q12345678@ybl on 26-12-26.UPI Ref 636055556666. Not you, https://kotak.com/KBANKT/Fraud", "90.0||q12345678@ybl|636055556666|UPI")
        sms("Rs.250.00 Dr. from A/C XXXXXX1234 and Cr. to uberindia@hdfcbank. Ref:636077778888. AvlBal:Rs1000.10(2026:12:26 19:26:35). Not you? Call 18005700-BOB", "250.0|Uber|uberindia@hdfcbank|636077778888|UPI")
        sms("A/c X0298 debited INR 120.00 Dt 26-12-26 19:26 to GUJARAT GAS LTD thru UPI:636088889999.Bal INR 4500.25 Not u?Fwd this SMS to 9264092640 to block UPI -PNB", "120.0|Gujarat Gas||636088889999|UPI")
    }

    @Test fun apps() {
        app("Google Pay", "You paid ₹250.00 to Swiggy", "250.0|Swiggy|||UPI")
        app("₹60 paid to Raju Tea Stall", "Tap to see details", "60.0|Raju Tea Stall|||UPI")
        app("Payment successful", "₹1,250 paid to Asha Patel", "1250.0|Asha Patel|||UPI")
        app("PhonePe", "Payment of ₹99 to Kishan Kirana was successful", "99.0|Kishan Kirana|||UPI")
        app("Paytm", "₹20 Paid Successfully to Metro Card Recharge", "20.0|Metro|||UPI")
        app("Sent ₹500 to Asha", "Paid from HDFC Bank 1234", "500.0|Asha|||UPI")
        app("HDFC Bank", "Sent Rs.20.00 From HDFC Bank A/C x1234 To RAMESH On 26/12/26 Ref 636012345679", "20.0|Ramesh||636012345679|UPI")
        app("Asha Patel paid you ₹500.00", "Tap to view", null)
        app("Google Pay", "You received ₹500 from Asha", null)
        app("Google Pay", "Asha requested ₹500 from you", null)
        app("PhonePe", "Get flat ₹50 cashback when you pay ₹200 to any shop", null)
        app("Paytm", "₹50 cashback added to your account", null)
        app("Payment failed", "₹250 to Swiggy", null)
        app("Payment pending", "₹250 paid to Swiggy", null)
        app("Offer ends today", "Paid ₹99 last time? Pay now and win ₹1000", null)
    }

    @Test fun nothingToAdd() {
        none("Credit Alert!\nRs.500.00 credited to HDFC Bank A/c XX1234 on 26-12-26 from VPA asha@okaxis (UPI 636012345678)")
        none("Dear SBI User, your A/c X1234-credited by Rs.500 on 26Dec26 transfer from ASHA Ref No 636012345678 -SBI")
        none("Dear Customer, Acct XX123 is credited with Rs 500.00 on 26-Dec-26 from ASHA. UPI:636012345678-ICICI Bank.")
        none("INR 500.00 credited to A/c no. XX1234 on 26-12-26 at 19:26:35 IST. Info - UPI/P2A/636012345678/ASHA. Axis Bank")
        none("123456 is the OTP for txn of INR 799.00 at AMAZON on HDFC Bank card ending 1234. Valid till 19:30. Do not share OTP")
        none("ASHA has requested money from you on Google Pay. On approving the request, INR 500.00 will be debited from your A/c XX1234 - HDFC Bank")
        none("E-Mandate! Rs.199.00 will be deducted on 05/11/26 For Netflix mandate UMN abc@hdfcbank Maintain Balance -HDFC Bank A/c 1234")
        none("Your UPI-Mandate for Rs.199.00 is successfully created towards NETFLIX from A/c No: XXXXXX1234. UMN:abc@okhdfc")
        none("Your UPI transaction of Rs 250.00 from A/c XX1234 to SWIGGY has failed. Ref 636012345678. Amount, if debited, will be refunded")
        none("Your HDFC Bank Credit Card XX1234 statement: total due Rs.12,500.00, min due Rs.625.00 is due on 05-01-27")
        none("Rs 500 off! You paid too much for pizza last time. Use code PAY50 to win.")
        none("Avl Bal in A/c XX1234 on 26-Dec-26 is INR 45,000.00")
        none("Hi, I sent you Rs 500 yesterday, did you get it? My account 1234")
    }

    @Test fun cashIsNotSpending() = assertEquals(Kind.OTHER, Reader.read("Withdrawn Rs.5000 From HDFC Bank Card x1234 At ATM MG ROAD On 2026-12-26:10:20:30 Bal Rs.4500", Via.SMS)!!.kind)

    @Test fun footerAboutOtpIsFine() = sms("ICICI Bank Acct XX123 debited for Rs 10.00 on 26-Dec-26; CHAI CORNER credited. UPI:636012345612. Never share your OTP or PIN.", "10.0|Chai Corner||636012345612|UPI")

    @Test fun guesses() {
        for ((s, c) in listOf("Swiggy" to "food", "Kishan Kirana" to "groceries", "Shree Ganesh Medical Store" to "health", "Raju Tea Stall" to "food", "uberindia" to "transport", "HP PETROL PUMP" to "fuel", "Gujarat Gas" to "bills", "chai" to "food", "auto" to "transport", "rent" to "home", "Netflix" to "subs", "New Fashion Point" to "shopping")) assertEquals(s, c, Guess.cat(s))
        for (s in listOf("Asha Patel", "Ramesh Kumar", "xyz")) assertNull(s, Guess.cat(s))
    }
}
