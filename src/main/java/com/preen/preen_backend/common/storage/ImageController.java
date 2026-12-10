package com.preen.preen_backend.common.storage;


import com.preen.preen_backend.common.response.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/images")
public class ImageController {

    private final ImageUploadService imageUploadService;

    public ImageController(ImageUploadService imageUploadService) {
        this.imageUploadService = imageUploadService;
    }

    /**
     * HOST 회원만 호출할 수 있다(SecurityConfig). 숙소·객실 저장 API에는 key를 보내면 되고, url은 미리보기용이다.
     * (예전처럼 url을 보내도 서버가 key로 바꿔 저장한다.)
     * 업로드한 사진은 숙소 화면에서 누구나 볼 수 있으므로 비공개 파일(사업자등록증 등)은 이 API로 올리지 않는다.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ImageUploadResponse> upload(@RequestPart("file") MultipartFile file) {
        ImageUploadService.UploadedImage image = imageUploadService.upload(file);
        return ApiResponse.ok(new ImageUploadResponse(image.key(), image.url()));
    }

    public record ImageUploadResponse(String key, String url) {
    }
}
