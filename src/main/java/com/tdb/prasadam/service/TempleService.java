package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.TempleResponse;
import java.util.List;

public interface TempleService {
    List<TempleResponse> list(Long accountId);
}
