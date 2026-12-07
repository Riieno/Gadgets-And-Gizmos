package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.control.ComputeBudget;

// Run the normal ACC without CPU, RAM or SSD requirements
public class CreativeAdvancedContraptionControllerBlock extends AdvancedContraptionControllerBlock implements ComputeBudget.RequirementsOverride{
    public CreativeAdvancedContraptionControllerBlock(Properties properties){ super(properties); }

    @Override public ComputeBudget.Requirements computeRequirements(ComputeBudget.Requirements configured){
        return ComputeBudget.Requirements.NONE;
    }
}
