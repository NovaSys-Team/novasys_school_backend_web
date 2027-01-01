package com.novasys.school.tracking.service;

import com.novasys.school.tracking.dto.ChildTripResponse;
import com.novasys.school.tracking.repository.ChildTripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Tells a parent which running trips their children are on, so the app can open the live map. */
@Service
@Transactional(readOnly = true)
public class ChildTripService {

    private final ChildTripRepository repository;

    public ChildTripService(ChildTripRepository repository) {
        this.repository = repository;
    }

    public List<ChildTripResponse> runningTripsOf(Long parentId) {
        return repository.findRunningTripsOfParent(parentId);
    }
}
