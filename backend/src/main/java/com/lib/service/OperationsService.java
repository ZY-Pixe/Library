package com.lib.service;

import java.util.List;
import java.util.Map;

public interface OperationsService {
    List<Map<String, Object>> list(String resource);
    Map<String, Object> act(String action, Map<String, Object> body);
    boolean checkOpening(Long seatId, java.time.LocalDate date, String period);
    Map<String, Object> openingForBuilding(Long buildingId, java.time.LocalDate date);
    Map<String, Object> rules();
    void finishEndedReservations();
    void processOperations();
    void lockReservationQueue();
    void prepareReservation(Long seatId, java.time.LocalDate date, Long userId);
    void cancelOtherWaitlists(Long userId);
    void allocateWaitlist(java.time.LocalDate date);
    void checkWaitlistAccess(Long seatId, java.time.LocalDate date);
}
