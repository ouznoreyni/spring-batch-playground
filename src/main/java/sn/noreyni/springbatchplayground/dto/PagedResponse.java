package sn.noreyni.springbatchplayground.dto;

import java.util.List;

public record PagedResponse<T>(
        List<T> content,
        String nextCursor,
        boolean hasNext,
        int size
) {}
