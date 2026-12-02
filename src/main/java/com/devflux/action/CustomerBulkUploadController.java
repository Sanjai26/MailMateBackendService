package com.devflux.action;

import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.devflux.entity.CustomerBulkUploadEntity;
import com.devflux.repository.CustomerBulkUploadRepository;
import com.devflux.service.CustomerBulkUploadStorageService;
import com.devflux.service.CustomerBulkUploadWorker;
import com.devflux.service.XLSXService;

@RestController
@RequestMapping("/api")
public class CustomerBulkUploadController
{

	private final XLSXService					xlsxService;

	private CustomerBulkUploadStorageService	storageService;
	
	private final CustomerBulkUploadRepository bulkUploadRepository;
	
	private CustomerBulkUploadWorker worker;

	CustomerBulkUploadController(XLSXService xlsxService, @Autowired CustomerBulkUploadStorageService storageService, CustomerBulkUploadRepository bulkUploadRepository)
	{
		this.xlsxService = xlsxService;
		this.storageService = storageService;
		this.bulkUploadRepository = bulkUploadRepository;
	}


	@GetMapping("/user-bulk-upload-blank-template")
	public ResponseEntity<byte[]> getUserBulkUploadBlankTemplate() throws IOException
	{
		byte[] file = xlsxService.createCustomerBulkUploadBlankTemplate();

		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Customer_Template.xlsx\"")
				.contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).contentLength(file.length).body(file);
	}

	@GetMapping("/user-bulk-upload-data-template")
	public ResponseEntity<byte[]> getUserBulkUploadTemplateWithData() throws IOException
	{
		byte[] file = xlsxService.createCustomerBulkUploadBlankTemplateWithData();

		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Customer_Template.xlsx\"")
				.contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).contentLength(file.length).body(file);
	}
	
	@PostMapping(value = "/bulk-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file, Principal principal) throws IOException
	{
		String name = file.getOriginalFilename();
		if (file.isEmpty() || name == null || !name.toLowerCase().endsWith(".xlsx"))
		{
			return ResponseEntity.badRequest().body(Map.of("message", "Upload a non-empty .xlsx file"));
		}
		String user = principal != null ? principal.getName() : "system";
	    CustomerBulkUploadEntity saved = storageService.save(file, user);   // row is PENDING and committed
	    worker.enqueue(saved.getId());                                       // starts now or waits in queue
	    return ResponseEntity.accepted().body(Map.of("id", saved.getId(), "status", saved.getStatus()));
	}
	
	@GetMapping("/bulk-upload")
	public List<CustomerBulkUploadEntity> list(Principal principal)
	{
		return bulkUploadRepository.findByCreatedByOrderByIdDesc(principal.getName());
	}

	@GetMapping("/bulk-upload/{id}/result")
	public ResponseEntity<Resource> result(@PathVariable Long id) throws IOException
	{
		CustomerBulkUploadEntity e = bulkUploadRepository.findById(id).orElseThrow();
		if (e.getResultFileName() == null)
		{
			return ResponseEntity.notFound().build();
		}
		Resource r = new UrlResource(storageService.resultPath(e.getResultFileName()).toUri());
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"result_" + e.getOriginalName() + "\"").body(r);
	}
}
