package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.payload.ImageUploadResult;
import com.example.cafemanagementsystem.domains.menu.service.CatalogImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_CATALOG_IMAGE;

@RestController
@RequiredArgsConstructor
public class AdminImageController {
    private final CatalogImageStorage storage;

    @PostMapping(path = "/app/admin/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<ImageUploadResult> upload(MultipartHttpServletRequest request) {
        var files = request.getFiles("file");
        if (files.size() != 1 || request.getMultiFileMap().size() != 1) {
            throw new BaseException(INVALID_CATALOG_IMAGE);
        }
        return BaseResponse.success(new ImageUploadResult(storage.upload(files.get(0))));
    }
}
