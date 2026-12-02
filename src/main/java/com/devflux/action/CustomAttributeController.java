package com.devflux.action;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devflux.dto.CutomAttributeDefinitionDTO;
import com.devflux.service.CustomerAttributeService;

@RestController
@RequestMapping("/api")
public class CustomAttributeController
{
	private CustomerAttributeService attributeService;
	
	CustomAttributeController(@Autowired CustomerAttributeService attributeService)
	{
		this.attributeService = attributeService;
	}

	@GetMapping("/customAttributeDefinition")
	public List<CutomAttributeDefinitionDTO> getAllUserAttributes()
	{
		List<CutomAttributeDefinitionDTO> attributeDefinitionDTOs = attributeService.getAllCustomAttribute();
		return attributeDefinitionDTOs;
	}
	
	@GetMapping("/customAttributeDefinition/{id}")
	public CutomAttributeDefinitionDTO getUserAttributeById(@PathVariable long id)
	{
		CutomAttributeDefinitionDTO attributeDefinitionDTOs = attributeService.getCustomAttributeById(id);
		return attributeDefinitionDTOs;
	}
	
	@PutMapping("/customAttributeDefinition/{id}")
	public ResponseEntity<Map<String, String >> modifyCustomerById(@RequestBody CutomAttributeDefinitionDTO attributeDefinitionDTO, @PathVariable long id)
	{
		Map<String, String > response= attributeService.modifyCustomer( attributeDefinitionDTO,   id);
		return new ResponseEntity<>(response, HttpStatus.OK);
	}
	
}
