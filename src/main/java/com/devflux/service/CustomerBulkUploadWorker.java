package com.devflux.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import com.devflux.entity.CustomerBulkUploadEntity;
import com.devflux.repository.CustomerBulkUploadRepository;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

@Component
public class CustomerBulkUploadWorker
{
    private final CustomerBulkUploadRepository     repo;
    private final CustomerBulkUploadStorageService storage;
    private final XLSXService                      uploadService;

    // one thread = one file at a time, extra uploads wait in the queue (FIFO)
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bulk-upload-worker");
        t.setDaemon(true);
        return t;
    });

    CustomerBulkUploadWorker(XLSXService uploadService, CustomerBulkUploadStorageService storage, CustomerBulkUploadRepository repo)
    {
        this.uploadService = uploadService;
        this.storage = storage;
        this.repo = repo;
    }

    // on startup: put interrupted jobs back to PENDING, then re-queue everything pending in order
    @PostConstruct
    void recover()
    {
        repo.findByStatusOrderByIdAsc(CustomerBulkUploadEntity.Status.PROCESSING).forEach(e -> {
            e.setStatus(CustomerBulkUploadEntity.Status.PENDING);
            repo.save(e);
        });
        repo.findByStatusOrderByIdAsc(CustomerBulkUploadEntity.Status.PENDING)
            .forEach(e -> enqueue(e.getId()));
    }

    @PreDestroy
    void shutdown()
    {
        executor.shutdown();
    }

    /** Called right after upload. Starts now if idle, otherwise waits in line. */
    public void enqueue(long jobId)
    {
        executor.submit(() -> process(jobId));
    }

    private void process(long jobId)
    {
        CustomerBulkUploadEntity job = repo.findById(jobId).orElse(null);
        if (job == null || job.getStatus() != CustomerBulkUploadEntity.Status.PENDING)
        {
            return; // deleted or already handled
        }

        job.setStatus(CustomerBulkUploadEntity.Status.PROCESSING);
        repo.save(job);

        try
        {
            Map<String, Object> result = uploadService.processCustomerFromExcel(storage.inputPath(job.getInputFileName()));

            String resultName = UUID.randomUUID() + "_result.xlsx";
            writeResult(storage.resultPath(resultName), result);

            job.setResultFileName(resultName);
            job.setStatus(CustomerBulkUploadEntity.Status.COMPLETED);
        }
        catch (Exception e)
        {
            job.setStatus(CustomerBulkUploadEntity.Status.FAILED);
            try
            {
                String resultName = UUID.randomUUID() + "_result.xlsx";
                writeResult(storage.resultPath(resultName),
                        Map.of("success", 0, "failed", 1, "errors", List.of("File error: " + e.getMessage())));
                job.setResultFileName(resultName);
            }
            catch (IOException ignored)
            {
            }
        }
        job.setCompletedAt(LocalDateTime.now());
        repo.save(job);
    }

	@SuppressWarnings("unchecked")
	private void writeResult(Path path, Map<String, Object> result) throws IOException
	{
		try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(path))
		{
			XSSFSheet s = wb.createSheet("Result");
			s.createRow(0).createCell(0).setCellValue("Success: " + result.get("success"));
			s.createRow(1).createCell(0).setCellValue("Failed: " + result.get("failed"));
			int r = 3;
			for (String err : (List<String>) result.get("errors"))
			{
				s.createRow(r++).createCell(0).setCellValue(err);
			}
			s.setColumnWidth(0, 80 * 256);
			wb.write(out);
		}
	}
}