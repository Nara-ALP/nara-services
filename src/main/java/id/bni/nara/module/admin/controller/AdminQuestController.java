package id.bni.nara.module.admin.controller;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.module.admin.model.dto.request.QuestUpsertRequest;
import id.bni.nara.module.admin.model.dto.response.QuestAdminDto;
import id.bni.nara.module.admin.model.dto.response.QuestPublishResultDto;
import id.bni.nara.module.admin.service.AdminQuestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/quests")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — Quest", description = "Kelola & terbitkan quest template (Khusus ADMIN)")
public class AdminQuestController {

    private final AdminQuestService questService;

    public AdminQuestController(AdminQuestService questService) {
        this.questService = questService;
    }

    @GetMapping
    @Operation(summary = "Daftar quest template + statistik (offered/active/claimed)")
    public ApiResponse<List<QuestAdminDto>> listQuests() {
        return ApiResponse.success(questService.listQuests());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Buat quest template (belum terbit)")
    public ApiResponse<QuestAdminDto> createQuest(
            @AuthenticationPrincipal AuthPrincipal admin,
            @Valid @RequestBody QuestUpsertRequest request
    ) {
        return ApiResponse.success(questService.createQuest(admin.userId(), request));
    }

    @PutMapping("/{questId}")
    @Operation(summary = "Ubah quest template (kode tidak bisa diubah; quest yang sudah terkirim tidak berubah)")
    public ApiResponse<QuestAdminDto> updateQuest(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String questId,
            @Valid @RequestBody QuestUpsertRequest request
    ) {
        return ApiResponse.success(questService.updateQuest(admin.userId(), questId, request));
    }

    @PostMapping("/{questId}/publish")
    @Operation(summary = "Terbitkan quest ke semua nasabah aktif yang mengizinkan personalisasi quest")
    public ApiResponse<QuestPublishResultDto> publishQuest(
            @AuthenticationPrincipal AuthPrincipal admin,
            @PathVariable String questId
    ) {
        return ApiResponse.success(questService.publishQuest(admin.userId(), questId));
    }
}
