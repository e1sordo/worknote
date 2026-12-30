package es.e1sordo.worknote.dto;

public record UpdateWorklogDto(String startTime,
                               int durationInMinutes,
                               String summary) {
}
