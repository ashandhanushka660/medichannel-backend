package com.medichannel.dto.session;

import java.util.List;

public record DoctorSessionPageResponse(
        List<DoctorSessionResponse> content,
        int page,
        int totalPages,
        boolean first,
        boolean last
) {
}
