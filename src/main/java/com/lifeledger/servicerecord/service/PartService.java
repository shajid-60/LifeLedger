package com.lifeledger.servicerecord.service;

import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.servicerecord.domain.Part;
import com.lifeledger.servicerecord.dto.PartRequest;
import com.lifeledger.servicerecord.dto.PartResponse;
import com.lifeledger.servicerecord.mapper.ServiceRecordMapper;
import com.lifeledger.servicerecord.repository.PartRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * The part catalogue: anyone logged in can browse it, repair shops and admins can add to it.
 */
@Service
@Transactional(readOnly = true)
public class PartService {

    private final PartRepository parts;
    private final ServiceRecordMapper mapper;
    private final CurrentUserProvider currentUser;

    public PartService(PartRepository parts, ServiceRecordMapper mapper, CurrentUserProvider currentUser) {
        this.parts = parts;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    public Page<PartResponse> list(String search, Pageable pageable) {
        currentUser.currentUserId(); // 401 if anonymous
        Page<Part> page = StringUtils.hasText(search)
                ? parts.search(search.trim(), pageable)
                : parts.findAll(pageable);
        return page.map(mapper::toResponse);
    }

    @Transactional
    public PartResponse create(PartRequest request) {
        if (!currentUser.hasRole("REPAIR_SHOP") && !currentUser.hasRole("ADMIN")) {
            throw new ForbiddenException("Only repair shops and admins can add parts");
        }
        String partNumber = request.partNumber().trim().toUpperCase(Locale.ROOT);
        if (parts.existsByPartNumberIgnoreCase(partNumber)) {
            throw new ConflictException("A part with number " + partNumber + " already exists");
        }
        Part part = parts.save(new Part(
                request.name().trim(), partNumber, request.kind().trim().toUpperCase(Locale.ROOT)));
        return mapper.toResponse(part);
    }
}
