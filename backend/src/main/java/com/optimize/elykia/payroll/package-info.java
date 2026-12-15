@org.springframework.modulith.ApplicationModule(
        id = "payroll",
        displayName = "Payroll & Commissions",
        type = org.springframework.modulith.ApplicationModule.Type.CLOSED,
        allowedDependencies = {
                "entities",
                "securities",
                "shared",
                "organization",
                "finance",
                "sale",
                "tontine",
                "carnet",
                "commercialstock :: api",
                "notification :: api"
        }
)
package com.optimize.elykia.payroll;
