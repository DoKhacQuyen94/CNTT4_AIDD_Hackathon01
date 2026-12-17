package com.pawcare.dto;

public record DailyReportResponse(
    String date,
    KennelCapacity smallCapacity,
    KennelCapacity largeCapacity,
    int completedCount,
    int baseRevenue,
    int totalRescheduleFee,
    int totalDiscount,
    int netRevenue) {

  public record KennelCapacity(long used, long remaining, long maxCapacity) {}
}
