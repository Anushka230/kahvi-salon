package com.kahvi.salon.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/** amountPaid is what was actually collected in the salon (revenue is based only on recorded payments); method: CASH, CARD or OTHER. */
public record CompleteRequest(@DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal amountPaid,
                              @Pattern(regexp = "CASH|CARD|OTHER", message = "Method must be CASH, CARD or OTHER") String method) { }
