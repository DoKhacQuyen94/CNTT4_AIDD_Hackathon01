package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleLog;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {

  public static final int MAX_CAPACITY_PER_TYPE = 4;
  private static final int MAX_RESCHEDULES = 2;
  private static final String LOYALTY_CODE_PAW10 = "PAW10";
  private static final int MAX_PAW10_DISCOUNT = 100_000;

  private final StayRepository stayRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final LocalDate today;

  public StayService(
      StayRepository stayRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.today = DateValidation.parseStrictDate(configuredToday, "pawcare.today");
  }

  public List<Stay> listStays(String rawPetName, String rawStatus) {
    String petName = (rawPetName == null || rawPetName.trim().isEmpty()) ? null : rawPetName.trim();
    StayStatus status = parseOptionalStatus(rawStatus);
    return stayRepository.searchStays(petName, status);
  }

  @Transactional
  public Stay createStay(CreateStayRequest req) {
    if (req == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    String petName = requireNonBlank(req.petName(), "petName");
    String ownerName = requireNonBlank(req.ownerName(), "ownerName");
    KennelType kennelType = parseKennelType(req.kennelType());
    LocalDate checkInDate = DateValidation.parseStrictDate(req.checkInDate(), "checkInDate");
    if (checkInDate.isBefore(today)) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "checkInDate cannot be earlier than " + today);
    }
    if (req.nights() == null || req.nights() < 1 || req.nights() > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }

    ensureCapacityAvailable(checkInDate, kennelType);

    int totalPrice = kennelType.getPricePerNight() * req.nights();
    Stay stay = new Stay();
    stay.setPetName(petName);
    stay.setOwnerName(ownerName);
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(req.nights());
    stay.setTotalPrice(totalPrice);
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }

  @Transactional
  public Stay cancelStay(Long stayId) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  @Transactional
  public RescheduleResponse rescheduleStay(Long stayId, RescheduleRequest req) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (req == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    LocalDate newDate = DateValidation.parseStrictDate(req.newDate(), "newDate");
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate cannot be earlier than " + today);
    }
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "newDate must be different from current checkInDate");
    }
    if (stay.getRescheduleCount() >= MAX_RESCHEDULES) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit reached");
    }

    long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
    if (daysBefore < 0) {
      throw new ApiException(
          HttpStatus.CONFLICT, "Cannot reschedule a stay whose check-in date has passed");
    }

    ensureCapacityAvailable(newDate, stay.getKennelType());

    int fee = calculateRescheduleFee(daysBefore, stay.getTotalPrice());
    LocalDate oldDate = stay.getCheckInDate();

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    Stay saved = stayRepository.save(stay);

    rescheduleLogRepository.save(
        new RescheduleLog(saved.getId(), oldDate, newDate, daysBefore, fee, today));
    List<RescheduleLog> history = rescheduleLogRepository.findByStayIdOrderByIdAsc(saved.getId());
    return new RescheduleResponse(saved, fee, history);
  }

  public List<RescheduleLog> getRescheduleHistory(Long stayId) {
    findStayOrThrow(stayId);
    return rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId);
  }

  @Transactional
  public Stay completeStay(Long stayId, CompleteStayRequest req) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }

    String rawCode = req == null ? null : req.loyaltyCode();
    int discount = calculateDiscount(rawCode, stay);
    int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;

    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setStatus(StayStatus.COMPLETED);
    return stayRepository.save(stay);
  }

  private Stay findStayOrThrow(Long stayId) {
    return stayRepository
        .findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
  }

  private void ensureCapacityAvailable(LocalDate date, KennelType kennelType) {
    long usedCapacity =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          kennelType + " kennel capacity is full for " + date + " (max " + MAX_CAPACITY_PER_TYPE + ")");
    }
  }

  private int calculateRescheduleFee(long daysBefore, int totalPrice) {
    if (daysBefore >= 3) {
      return 0;
    }
    if (daysBefore >= 1) {
      return (int) Math.round(totalPrice * 0.15);
    }
    return (int) Math.round(totalPrice * 0.30);
  }

  private int calculateDiscount(String rawCode, Stay stay) {
    if (rawCode == null || rawCode.trim().isEmpty()) {
      return 0;
    }
    String code = rawCode.trim();
    if (!LOYALTY_CODE_PAW10.equals(code)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyalty code: " + code);
    }
    if (stay.getNights() < 2) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights");
    }
    int tenPercent = (int) Math.round(stay.getTotalPrice() * 0.10);
    return Math.min(MAX_PAW10_DISCOUNT, tenPercent);
  }

  private String requireNonBlank(String value, String fieldName) {
    if (value == null || value.trim().isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is required");
    }
    return value.trim();
  }

  private KennelType parseKennelType(String raw) {
    String val = requireNonBlank(raw, "kennelType").toUpperCase();
    try {
      return KennelType.valueOf(val);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
  }

  private StayStatus parseOptionalStatus(String rawStatus) {
    if (rawStatus == null || rawStatus.trim().isEmpty()) {
      return null;
    }
    try {
      return StayStatus.valueOf(rawStatus.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED, or COMPLETED");
    }
  }
}
