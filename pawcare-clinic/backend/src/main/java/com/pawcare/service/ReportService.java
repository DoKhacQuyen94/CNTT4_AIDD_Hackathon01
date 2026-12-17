package com.pawcare.service;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.DailyReportResponse.KennelCapacity;
import com.pawcare.model.KennelType;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

  private final StayRepository stayRepository;

  public ReportService(StayRepository stayRepository) {
    this.stayRepository = stayRepository;
  }

  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate date = DateValidation.parseStrictDate(rawDate, "date");

    long smallUsed =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.SMALL, StayStatus.BOOKED);
    long largeUsed =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.LARGE, StayStatus.BOOKED);

    int maxCap = StayService.MAX_CAPACITY_PER_TYPE;
    KennelCapacity smallCap =
        new KennelCapacity(smallUsed, Math.max(0, maxCap - smallUsed), maxCap);
    KennelCapacity largeCap =
        new KennelCapacity(largeUsed, Math.max(0, maxCap - largeUsed), maxCap);

    List<Stay> completedStays =
        stayRepository.findByCheckInDateAndStatusOrderByIdAsc(date, StayStatus.COMPLETED);

    int baseRevenue = 0;
    int totalRescheduleFee = 0;
    int totalDiscount = 0;
    int netRevenue = 0;

    for (Stay stay : completedStays) {
      baseRevenue += stay.getTotalPrice();
      totalRescheduleFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      netRevenue +=
          stay.getFinalAmount() != null
              ? stay.getFinalAmount()
              : (stay.getTotalPrice() + stay.getTotalFee() - stay.getDiscount());
    }

    return new DailyReportResponse(
        date.toString(),
        smallCap,
        largeCap,
        completedStays.size(),
        baseRevenue,
        totalRescheduleFee,
        totalDiscount,
        netRevenue);
  }
}
