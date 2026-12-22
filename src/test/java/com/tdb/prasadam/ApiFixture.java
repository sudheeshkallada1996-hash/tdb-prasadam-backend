package com.tdb.prasadam;

import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Registered explicitly only in the HTTP integration test.
@RestController
class ApiFixture {
    record Input(@NotNull @Min(value = 1, message = "Must be positive") Integer quantity) {}

    @GetMapping("/test/virtual")
    boolean virtual() {
        return Thread.currentThread().isVirtual();
    }

    @PostMapping("/test/input")
    void validate(@RequestBody @Valid Input input) {}

    @GetMapping("/test/conflict")
    void conflict() {
        throw new ConflictException("ALREADY_EXISTS", "Already exists");
    }

    @GetMapping("/test/missing")
    void missing() {
        throw new ResourceNotFoundException("Record not found");
    }

    @GetMapping("/test/unexpected")
    void unexpected() {
        throw new IllegalStateException("Internal detail");
    }
}
