package com.novasys.school.parent.service;

import com.novasys.school.entity.enums.Role;
import com.novasys.school.parent.dto.ParentProfileResponse;
import com.novasys.school.parent.exception.ParentException;
import com.novasys.school.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ParentService {

    static final String ACCOUNT_NOT_FOUND = "Your parent account no longer exists. Please log in again.";

    private final UserRepository userRepository;

    public ParentService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Loads the parent's profile from the database. The id always comes from the verified token,
     * so a parent can only ever read their own profile. 401 if the account was deleted or is no
     * longer a parent since the token was issued.
     */
    @Transactional(readOnly = true)
    public ParentProfileResponse getProfile(Long parentId) {
        return userRepository.findById(parentId)
                .filter(user -> user.getRole() == Role.PARENT)
                .map(ParentProfileResponse::from)
                .orElseThrow(() -> new ParentException(ACCOUNT_NOT_FOUND, HttpStatus.UNAUTHORIZED));
    }
}
