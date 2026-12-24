package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.history.IncidentCategory

fun AppStrings.label(c: IncidentCategory): String = when (c) {
    IncidentCategory.COURIER -> catCourier
    IncidentCategory.BANK_KYC -> catBankKyc
    IncidentCategory.FAKE_POLICE -> catFakePolice
    IncidentCategory.LOAN_LOTTERY -> catLoanLottery
    IncidentCategory.JOB_TASK -> catJobTask
    IncidentCategory.INVESTMENT -> catInvestment
    IncidentCategory.OTP_DURING_CALL -> catOtpDuringCall
    IncidentCategory.OTHER -> catOther
}
