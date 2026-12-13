package com.oliveconnect.controller.pressoirs;

import jakarta.validation.constraints.Size;

public record RefuserReceptionRequest(@Size(max = 300) String motif) {
}
