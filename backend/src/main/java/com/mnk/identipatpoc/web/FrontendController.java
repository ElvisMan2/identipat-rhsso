package com.mnk.identipatpoc.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FrontendController {
    @GetMapping({"/", "/registro", "/perfil"})
    public String frontend() {
        return "forward:/index.html";
    }
}
