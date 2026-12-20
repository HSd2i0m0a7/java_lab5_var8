package org.cargo.van.web.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.cargo.van.model.LoaderService;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class CreateVanRequest {
    private String email;
    private String phone;
    private String ownerName;
    private String type = "USER";
    private String sizeModel = "SMALL";
    private double basePrice;
    private int licensesCount = 1;
    private List<LoaderService> loaders = new ArrayList<>();
}