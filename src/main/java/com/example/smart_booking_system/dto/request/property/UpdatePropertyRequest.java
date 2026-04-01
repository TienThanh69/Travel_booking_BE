package com.example.smart_booking_system.dto.request.property;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

@Data
public class UpdatePropertyRequest {
    private String propertyName;
    private String description;
    private BigDecimal area;

    // amenities
    private List<String> amenities;

    // PropertyPolicies
    private boolean petsAllowed;
    private String petPolicyDescription;
    private boolean smokingAllowed;
    private String smokingPolicyDescription;
    private boolean childrenAllowed;
    private String childrenPolicyDescription;
    private LocalTime checkInTime;
    private LocalTime checkOutTime;
    private String quietHours;
    private boolean allowFreeCancellation;     // Cho phép hủy miễn phí?
    private Integer freeCancellationDays;      // Cho hủy trước bao nhiêu ngày?
    private String cancellationPolicyDescription;
    private Integer minimumAge;
    private boolean requiresPrepayment;
    private String prepaymentPolicy;
    private boolean securityDepositRequired;
    private BigDecimal securityDepositAmount;
    private String securityDepositDescription;

}
