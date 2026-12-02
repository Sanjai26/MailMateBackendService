package com.devflux.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.devflux.dto.CustomerAttributeDTO;
import com.devflux.dto.CustomerDTO;
import com.devflux.dto.CutomAttributeDefinitionDTO;
import com.devflux.entity.CustomerEntity;
import com.devflux.repository.CustomerBulkUploadRepository;

@Service
public class XLSXService
{
	private static final Logger				OUT			= LoggerFactory.getLogger(XLSXService.class);

	private static final int				MAX_ROWS	= 1000;

	private static final List<String>		BASE_HEADER	= List.of("id", "Operation Status", "Action", "First Name", "Last Name", "Email", "Phone", "Status");

	private final CustomerAttributeService	attributeService;

	private CustomerService					customerService;

	private CustomerBulkUploadRepository	customerBulkUploadRepository;

	XLSXService(CustomerAttributeService attributeService, CustomerService customerService, CustomerBulkUploadRepository customerBulkUploadRepository)
	{
		this.attributeService = attributeService;
		this.customerService = customerService;
		this.customerBulkUploadRepository = customerBulkUploadRepository;
	}

	public byte[] createCustomerBulkUploadBlankTemplate()
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (XSSFWorkbook workbook = new XSSFWorkbook())
		{
			List<String> header = new ArrayList<>(BASE_HEADER);

			XSSFSheet sheet = workbook.createSheet("Customer");

			// header style
			XSSFFont font = workbook.createFont();
			font.setBold(true);
			font.setColor(IndexedColors.WHITE.getIndex());

			XSSFCellStyle headerStyle = workbook.createCellStyle();
			headerStyle.setFont(font);
			headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
			headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
			headerStyle.setAlignment(HorizontalAlignment.CENTER);
			headerStyle.setBorderBottom(BorderStyle.THIN);

			// text style so phone numbers keep leading zeros / +91
			XSSFCellStyle textStyle = workbook.createCellStyle();
			textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));

			// header row
			Row headerRow = sheet.createRow(0);
			for (int i = 0; i < header.size(); i++)
			{
				Cell cell = headerRow.createCell(i);
				cell.setCellValue(header.get(i));
				cell.setCellStyle(headerStyle);
				sheet.setColumnWidth(i, 20 * 256);
			}
			sheet.setColumnWidth(5, 32 * 256); // Email wider

			// dropdowns
			addDropdown(sheet, header.indexOf("Action"), "ADD", "UPDATE", "DELETE");

			addDropdown(sheet, header.indexOf("Status"), "ACTIVE", "INACTIVE");

			// freeze header + filter
			sheet.createFreezePane(0, 1);
			sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, header.size() - 1));
			attributeService.getAllCustomAttribute().forEach(attr -> {
				if (attr.isStatus())
				{
					if (attr.getAttributeType().equalsIgnoreCase("DROPDOWN") && attr.getValues() != null && !attr.getValues().isEmpty())
					{
						addDropdown(sheet, header.size(), attr.getValues().toArray(new String[0]));
					}
					else
					{
						Cell cell = headerRow.createCell(header.size());
						cell.setCellValue(attr.getAttributeName());
						cell.setCellStyle(headerStyle);
						sheet.setColumnWidth(header.size(), 20 * 256);
						header.add(attr.getAttributeName()); // skip inactive
																// attributes
					}

				}
			});
			workbook.write(out);

		}
		catch (IOException e)
		{
			OUT.error("Failed to create Excel template", e);
		}
		return out.toByteArray();
	}

	public byte[] createCustomerBulkUploadBlankTemplateWithData()
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (XSSFWorkbook workbook = new XSSFWorkbook())
		{
			List<String> header = new ArrayList<>(BASE_HEADER);
			XSSFSheet sheet = workbook.createSheet("Customer");

			// styles
			XSSFFont font = workbook.createFont();
			font.setBold(true);
			font.setColor(IndexedColors.WHITE.getIndex());

			XSSFCellStyle headerStyle = workbook.createCellStyle();
			headerStyle.setFont(font);
			headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
			headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
			headerStyle.setAlignment(HorizontalAlignment.CENTER);
			headerStyle.setBorderBottom(BorderStyle.THIN);

			XSSFCellStyle textStyle = workbook.createCellStyle();
			textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));

			// 1. add custom attribute columns to header list FIRST
			Map<Integer, String[]> dropdownCols = new LinkedHashMap<>();
			for (CutomAttributeDefinitionDTO attr : attributeService.getAllCustomAttribute())
			{
				if (!attr.isStatus() || header.contains(attr.getAttributeName()))
				{
					continue; // skip inactive / duplicate names
				}
				header.add(attr.getAttributeName());
				if ("DROPDOWN".equalsIgnoreCase(attr.getAttributeType()) && attr.getValues() != null && !attr.getValues().isEmpty())
				{
					dropdownCols.put(header.size() - 1, attr.getValues().toArray(new String[0]));
				}
			}

			// 2. header row (base + custom)
			Row headerRow = sheet.createRow(0);
			for (int i = 0; i < header.size(); i++)
			{
				Cell cell = headerRow.createCell(i);
				cell.setCellValue(header.get(i));
				cell.setCellStyle(headerStyle);
				sheet.setColumnWidth(i, 20 * 256);
			}

			int idCol = header.indexOf("id");
			int firstNameCol = header.indexOf("First Name");
			int lastNameCol = header.indexOf("Last Name");
			int emailCol = header.indexOf("Email");
			int phoneCol = header.indexOf("Phone");
			int statusCol = header.indexOf("Status");

			sheet.setColumnWidth(emailCol, 32 * 256);

			// 3. dropdowns
			addDropdown(sheet, header.indexOf("Action"), "ADD", "UPDATE", "DELETE");
			addDropdown(sheet, statusCol, "ACTIVE", "INACTIVE");
			dropdownCols.forEach((col, values) -> addDropdown(sheet, col, values));

			// phone column as text for the whole column
			sheet.setDefaultColumnStyle(phoneCol, textStyle);

			// 4. freeze + filter (after all columns exist)
			sheet.createFreezePane(0, 1);
			sheet.setAutoFilter(new CellRangeAddress(0, 0, 0, header.size() - 1));

			// 5. data rows
			int rowNum = 1;
			for (CustomerDTO customer : customerService.getAllcustomersWithAttributes())
			{
				Row row = sheet.createRow(rowNum++);

				row.createCell(idCol).setCellValue(customer.getId());
				row.createCell(firstNameCol).setCellValue(customer.getFirstName());
				row.createCell(lastNameCol).setCellValue(customer.getLastName());
				row.createCell(emailCol).setCellValue(customer.getMailAddress());

				Cell phone = row.createCell(phoneCol);
				phone.setCellStyle(textStyle);
				phone.setCellValue(customer.getPhoneNumber());

				row.createCell(statusCol).setCellValue(customer.isActive() ? "ACTIVE" : "INACTIVE");

				if (customer.getAttributes() != null)
				{
					for (CustomerAttributeDTO attr : customer.getAttributes())
					{
						int colIndex = header.indexOf(attr.getName());
						if (colIndex != -1)
						{
							row.createCell(colIndex).setCellValue(attr.getValue());
						}
					}
				}
			}

			workbook.write(out);
		}
		catch (IOException e)
		{
			OUT.error("Failed to create Excel template", e);
		}
		return out.toByteArray();
	}

	private void addDropdown(XSSFSheet sheet, int col, String... values)
	{
		DataValidationHelper helper = sheet.getDataValidationHelper();
		DataValidationConstraint constraint = helper.createExplicitListConstraint(values);
		CellRangeAddressList range = new CellRangeAddressList(1, MAX_ROWS, col, col);

		DataValidation validation = helper.createValidation(constraint, range);
		validation.setShowErrorBox(true);
		validation.setErrorStyle(DataValidation.ErrorStyle.STOP);
		validation.createErrorBox("Invalid value", "Pick a value from the dropdown.");
		sheet.addValidationData(validation);
	}

	public Map<String, Object> processCustomerFromExcel(Path file) throws IOException
	{
		List<String> errors = new ArrayList<>();
		int success = 0;
		DataFormatter fmt = new DataFormatter();

		// attribute name -> slot (1..5), active attributes only, loaded once
		Map<String, Integer> slotByName = attributeService.getAllCustomAttribute().stream().filter(CutomAttributeDefinitionDTO::isStatus)
				.collect(Collectors.toMap(CutomAttributeDefinitionDTO::getAttributeName, CutomAttributeDefinitionDTO::getOrder, (a, b) -> a));

		 try (InputStream in = Files.newInputStream(file); XSSFWorkbook wb = new XSSFWorkbook(in))
		    {
			XSSFSheet sheet = wb.getSheetAt(0);
			Row headerRow = sheet.getRow(0);
			if (headerRow == null)
			{
				throw new IllegalArgumentException("Header row missing");
			}

			Map<String, Integer> cols = new HashMap<>();
			for (Cell c : headerRow)
			{
				String h = fmt.formatCellValue(c).trim();
				if (!h.isEmpty())
				{
					cols.put(h, c.getColumnIndex());
				}
			}
			for (String required : List.of("Action", "First Name", "Email"))
			{
				if (!cols.containsKey(required))
				{
					throw new IllegalArgumentException("Missing column: " + required);
				}
			}

			// custom columns present in the sheet that match an active
			// definition
			Map<Integer, Integer> slotByColumn = new HashMap<>(); // column
																	// index ->
																	// slot
			cols.forEach((name, idx) -> {
				Integer slot = slotByName.get(name);
				if (slot != null && slot >= 1 && slot <= 5)
				{
					slotByColumn.put(idx, slot);
				}
			});

			for (int r = 1; r <= sheet.getLastRowNum(); r++)
			{
				Row row = sheet.getRow(r);
				if (row == null || isBlank(row, fmt))
				{
					continue;
				}
				try
				{
					String action = get(row, cols, "Action", fmt).toUpperCase();
					String idStr = get(row, cols, "id", fmt);

					if (action.equals("DELETE"))
					{
						customerService.deleteCustomer(parseId(idStr));
						success++;
						continue;
					}

					CustomerEntity entity = new CustomerEntity();
					entity.setFirstName(get(row, cols, "First Name", fmt));
					entity.setLastName(get(row, cols, "Last Name", fmt));
					entity.setMailAddress(get(row, cols, "Email", fmt));
					entity.setPhoneNumber(get(row, cols, "Phone", fmt));
					entity.setActive("ACTIVE".equalsIgnoreCase(get(row, cols, "Status", fmt)));

					// blank cell -> null, so UPDATE clears that attribute
					slotByColumn.forEach((colIdx, slot) -> {
						String val = fmt.formatCellValue(row.getCell(colIdx)).trim();
						setAttribute(entity, slot, val.isEmpty() ? null : val);
					});

					switch (action)
					{
					case "ADD" -> customerService.createNewCustomer(entity);
					case "UPDATE" -> customerService.changeUserDetails(entity, parseId(idStr));
					default -> throw new IllegalArgumentException("Invalid action '" + action + "'");
					}
					success++;
				}
				catch (Exception e)
				{
					errors.add("Row " + (r + 1) + ": " + e.getMessage());
				}
			}
		}
		return Map.of("success", success, "failed", errors.size(), "errors", errors);
	}

	private long parseId(String idStr)
	{
		if (idStr == null || idStr.isEmpty())
		{
			throw new IllegalArgumentException("id is required for UPDATE/DELETE");
		}
		try
		{
			return Long.parseLong(idStr);
		}
		catch (NumberFormatException e)
		{
			throw new IllegalArgumentException("Invalid id '" + idStr + "'");
		}
	}

	private void setAttribute(CustomerEntity e, int slot, String value)
	{
		switch (slot)
		{
		case 1 -> e.setAttribute1(value);
		case 2 -> e.setAttribute2(value);
		case 3 -> e.setAttribute3(value);
		case 4 -> e.setAttribute4(value);
		case 5 -> e.setAttribute5(value);
		default -> {
		}
		}
	}

	private String get(Row row, Map<String, Integer> cols, String name, DataFormatter fmt)
	{
		Integer idx = cols.get(name);
		return idx == null ? "" : fmt.formatCellValue(row.getCell(idx)).trim();
	}

	private boolean isBlank(Row row, DataFormatter fmt)
	{
		for (Cell c : row)
		{
			if (!fmt.formatCellValue(c).trim().isEmpty())
			{
				return false;
			}
		}
		return true;
	}
}