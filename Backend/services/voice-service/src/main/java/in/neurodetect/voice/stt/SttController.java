package in.neurodetect.voice.stt;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SttController {

	private final SttService sttService;

	public SttController(SttService sttService) {
		this.sttService = sttService;
	}

	@PostMapping(path = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public SttDtos.SttResponse transcribe(
			@RequestParam("audio") MultipartFile audio,
			@RequestParam(name = "clientRequestId", required = false) String clientRequestId,
			@RequestParam(name = "languageHint", defaultValue = "auto") String languageHint,
			@RequestParam(name = "task", defaultValue = "transcribe") String task) {
		return sttService.transcribe(audio, clientRequestId, languageHint);
	}
}
