package com.novasys.school.parent.controller;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.parent.dto.StudentRequest;
import com.novasys.school.parent.dto.StudentResponse;
import com.novasys.school.parent.service.ParentStudentService;
import com.novasys.school.tracking.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The logged-in parent's children. Needs a PARENT login token, which
 * ParentApiSecurityConfig already enforces for every /api/parent/** path.
 *
 * <p>The parent id always comes from the token and never from the request, so no endpoint
 * here takes a parent id.
 */
@RestController
@RequestMapping("/api/parent/students")
public class ParentStudentController {

    static final String CHILD_ADDED = "Child added.";
    static final String CHILD_UPDATED = "Child updated.";
    static final String CHILD_REMOVED = "Child removed.";

    private final ParentStudentService studentService;

    public ParentStudentController(ParentStudentService studentService) {
        this.studentService = studentService;
    }

    /** Every child of this parent that is still on the service. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<StudentResponse>>> list(
            @AuthenticationPrincipal AuthenticatedUser parent) {
        return ResponseEntity.ok(ApiResponse.ok(studentService.list(parent.id())));
    }

    /** One child. Another parent's child is reported as not found. */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<StudentResponse>> get(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.ok(studentService.get(parent.id(), id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<StudentResponse>> add(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @Valid @RequestBody StudentRequest request) {
        StudentResponse child = studentService.create(parent.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(child, CHILD_ADDED));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<StudentResponse>> edit(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable("id") Long id,
            @Valid @RequestBody StudentRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(studentService.update(parent.id(), id, request), CHILD_UPDATED));
    }

    /** Takes the child off the parent's list. The row stays; see ParentStudentService.remove. */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> remove(
            @AuthenticationPrincipal AuthenticatedUser parent,
            @PathVariable("id") Long id) {
        studentService.remove(parent.id(), id);
        return ResponseEntity.ok(ApiResponse.ok(null, CHILD_REMOVED));
    }
}
